/*
 * ============================================================================
 * Descrição: Cliente UDP que envia arquivos da pasta "cliente_arquivos"
 *            para o servidor em blocos de 1024 bytes. Manda um pacote e
 *            espera o ACK antes do próximo (pare-e-espere); se o ACK não
 *            chega, reenvia. No final manda o SHA-1 do arquivo.
 *            Mostra o percentual enviado e quanto falta.
 * Autora: Victórya Carolina Guimarães da Luz
 * Data de criação: 25/11/2026
 * ============================================================================
 */
package main

import (
	"bufio"
	"crypto/sha1"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"os"
	"path/filepath"
	"strings"
	"time"
)

const (
	PORTA      = 6000
	PASTA      = "cliente_arquivos"
	TAM_BLOCO  = 1024
	TIMEOUT    = time.Second
	TENTATIVAS = 5

	INICIO byte = 1
	DADOS  byte = 2
	FIM    byte = 3
	ACK    byte = 4
	OK     byte = 1
)

func main() {
	host := "127.0.0.1"
	if len(os.Args) > 1 {
		host = os.Args[1]
	}
	os.MkdirAll(PASTA, 0755)

	servidor, err := net.ResolveUDPAddr("udp4", fmt.Sprintf("%s:%d", host, PORTA))
	if err != nil {
		fmt.Println("Erro:", err)
		return
	}
	conn, err := net.ListenUDP("udp4", nil)
	if err != nil {
		fmt.Println("Erro:", err)
		return
	}
	defer conn.Close()

	scanner := bufio.NewScanner(os.Stdin)
	for {
		fmt.Println("\nComandos: UPLOAD <nome> | EXIT")
		fmt.Print("> ")
		if !scanner.Scan() {
			break
		}
		linha := strings.TrimSpace(scanner.Text())
		if strings.EqualFold(linha, "EXIT") {
			break
		}

		partes := strings.SplitN(linha, " ", 2)
		if len(partes) < 2 || !strings.EqualFold(partes[0], "UPLOAD") {
			fmt.Println("Comando inválido.")
			continue
		}
		caminho := filepath.Join(PASTA, strings.TrimSpace(partes[1]))
		info, err := os.Stat(caminho)
		if err != nil || info.IsDir() {
			fmt.Println("Arquivo não encontrado na pasta " + PASTA + ".")
			continue
		}
		if err := enviarArquivo(conn, servidor, caminho, info.Size()); err != nil {
			fmt.Println("\nFalha no envio:", err)
		}
	}
}

// manda INICIO, os blocos de DADOS e o FIM com o SHA-1
func enviarArquivo(conn *net.UDPConn, servidor *net.UDPAddr, caminho string, tamanho int64) error {
	nome := filepath.Base(caminho)
	if len(nome) > 255 {
		return errors.New("nome do arquivo muito longo")
	}
	arq, err := os.Open(caminho)
	if err != nil {
		return err
	}
	defer arq.Close()

	var seq uint32 = 0

	// INICIO: [1 B tipo][4 B seq][1 B tam nome][nome][8 B tamanho]
	pacote := cabecalho(INICIO, seq)
	pacote = append(pacote, byte(len(nome)))
	pacote = append(pacote, nome...)
	pacote = binary.BigEndian.AppendUint64(pacote, uint64(tamanho))
	if status, err := enviarEsperarAck(conn, servidor, pacote, seq); err != nil {
		return err
	} else if status != OK {
		return errors.New("servidor recusou o arquivo")
	}

	// DADOS: [1 B tipo][4 B seq][até 1024 B]
	sha := sha1.New()
	bloco := make([]byte, TAM_BLOCO)
	var enviados int64
	for {
		lidos, err := io.ReadFull(arq, bloco)
		if lidos == 0 {
			break
		}
		if err != nil && err != io.ErrUnexpectedEOF {
			return err
		}
		seq++
		sha.Write(bloco[:lidos])
		pacote = append(cabecalho(DADOS, seq), bloco[:lidos]...)
		if status, err := enviarEsperarAck(conn, servidor, pacote, seq); err != nil {
			return err
		} else if status != OK {
			return fmt.Errorf("servidor recusou o bloco %d", seq)
		}
		enviados += int64(lidos)
		fmt.Printf("\rEnviado: %3d%% (%d de %d bytes, faltam %d)",
			enviados*100/tamanho, enviados, tamanho, tamanho-enviados)
	}

	// FIM: [1 B tipo][4 B seq][20 B SHA-1]
	seq++
	pacote = append(cabecalho(FIM, seq), sha.Sum(nil)...)
	status, err := enviarEsperarAck(conn, servidor, pacote, seq)
	if err != nil {
		return err
	}
	if status == OK {
		fmt.Println("\nStatus da operação: SUCCESS (checksum confere)")
	} else {
		fmt.Println("\nStatus da operação: ERROR (checksum não confere)")
	}
	return nil
}

func cabecalho(tipo byte, seq uint32) []byte {
	return binary.BigEndian.AppendUint32([]byte{tipo}, seq)
}

// envia e espera o ACK com o mesmo seq; reenvia se der timeout
func enviarEsperarAck(conn *net.UDPConn, servidor *net.UDPAddr, pacote []byte, seq uint32) (byte, error) {
	resposta := make([]byte, 6) // ACK: [1 B tipo][4 B seq][1 B status]
	for tentativa := 1; tentativa <= TENTATIVAS; tentativa++ {
		if _, err := conn.WriteToUDP(pacote, servidor); err != nil {
			return 0, err
		}
		conn.SetReadDeadline(time.Now().Add(TIMEOUT))
		for {
			n, _, err := conn.ReadFromUDP(resposta)
			if err != nil {
				break // timeout (ou erro de rede): reenvia
			}
			if n == 6 && resposta[0] == ACK && binary.BigEndian.Uint32(resposta[1:5]) == seq {
				return resposta[5], nil
			}
			// ACK atrasado de outro pacote: ignora e continua esperando
		}
	}
	return 0, errors.New("servidor não respondeu")
}
