/*
 * ============================================================================
 * Descrição: Servidor UDP que recebe arquivos em blocos de 1024 bytes,
 *            confere o SHA-1 no final e grava o arquivo na pasta
 *            "servidor_arquivos". Cada pacote é confirmado com um ACK
 *            (pare-e-espere). Cada endereço de origem tem a sua transferência,
 *            então vários clientes podem enviar ao mesmo tempo.
 *            O protocolo está descrito no README.md.
 * Autora: Victórya Carolina Guimarães da Luz
 * Data de criação: 25/11/2026
 * ============================================================================
 */
package main

import (
	"bytes"
	"crypto/sha1"
	"encoding/binary"
	"hash"
	"io"
	"log"
	"net"
	"os"
	"path/filepath"
)

const (
	PORTA       = 6000
	PASTA       = "servidor_arquivos"
	INICIO byte = 1
	DADOS  byte = 2
	FIM    byte = 3
	ACK    byte = 4
	OK     byte = 1
	ERRO   byte = 2
)

// estado de uma transferência em andamento
type Transferencia struct {
	nome        string
	tamanho     int64
	recebidos   int64
	esperado    uint32 // seq do próximo pacote
	statusFinal byte   // guardado para repetir o ACK do FIM
	sha         hash.Hash
	arquivo     *os.File
	temporario  string
}

var transferencias = map[string]*Transferencia{}

func main() {
	arqLog, err := os.OpenFile("servidor.log", os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0644)
	if err != nil {
		log.Fatal(err)
	}
	defer arqLog.Close()
	log.SetOutput(io.MultiWriter(os.Stdout, arqLog)) // tela e arquivo

	os.MkdirAll(PASTA, 0755)

	conn, err := net.ListenUDP("udp4", &net.UDPAddr{Port: PORTA})
	if err != nil {
		log.Fatal(err)
	}
	defer conn.Close()
	log.Println("Servidor UDP iniciado na porta", PORTA)

	buffer := make([]byte, 2048)
	for {
		n, origem, err := conn.ReadFromUDP(buffer)
		if err != nil {
			continue
		}
		if n < 5 {
			continue // pacote curto demais
		}
		tipo := buffer[0]
		seq := binary.BigEndian.Uint32(buffer[1:5])
		status := tratar(origem.String(), tipo, seq, buffer[5:n])

		// ACK: [1 B tipo=4][4 B seq][1 B status]
		ack := []byte{ACK, 0, 0, 0, 0, status}
		binary.BigEndian.PutUint32(ack[1:5], seq)
		conn.WriteToUDP(ack, origem)
	}
}

// processa o pacote de acordo com o tipo e devolve o status do ACK
func tratar(origem string, tipo byte, seq uint32, resto []byte) byte {
	t := transferencias[origem]

	if tipo == INICIO {
		if t != nil && t.esperado == 1 {
			return OK // INICIO repetido (o ACK se perdeu)
		}
		return iniciar(origem, resto)
	}
	if t == nil || seq > t.esperado {
		return ERRO // sem transferência ou fora de ordem
	}
	if seq < t.esperado {
		// pacote repetido: não grava de novo, só confirma
		if tipo == FIM {
			return t.statusFinal
		}
		return OK
	}

	switch tipo {
	case DADOS:
		if _, err := t.arquivo.Write(resto); err != nil {
			log.Println("Erro ao gravar", t.nome, ":", err)
			return ERRO
		}
		t.sha.Write(resto)
		t.recebidos += int64(len(resto))
		t.esperado++
		return OK
	case FIM:
		if len(resto) < 20 {
			return ERRO
		}
		return finalizar(origem, t, resto[:20])
	}
	return ERRO
}

// lê nome e tamanho do arquivo e abre o arquivo temporário (.part)
func iniciar(origem string, resto []byte) byte {
	if antiga := transferencias[origem]; antiga != nil && antiga.arquivo != nil {
		antiga.arquivo.Close()
		os.Remove(antiga.temporario) // transferência anterior abandonada
	}
	delete(transferencias, origem)

	// [1 B tam nome][nome][8 B tamanho]
	if len(resto) < 1 {
		return ERRO
	}
	tamNome := int(resto[0])
	if len(resto) < 1+tamNome+8 {
		return ERRO
	}
	// Base tira qualquer caminho, para não gravar fora da pasta
	nome := filepath.Base(string(resto[1 : 1+tamNome]))
	if nome == "." || nome == ".." || nome == string(filepath.Separator) {
		return ERRO
	}

	t := &Transferencia{
		nome:        nome,
		tamanho:     int64(binary.BigEndian.Uint64(resto[1+tamNome:])),
		esperado:    1,
		statusFinal: OK,
		sha:         sha1.New(),
		temporario:  filepath.Join(PASTA, nome+".part"),
	}
	arq, err := os.Create(t.temporario)
	if err != nil {
		log.Println("Erro ao criar", t.temporario, ":", err)
		return ERRO
	}
	t.arquivo = arq
	transferencias[origem] = t

	log.Printf("INICIO arquivo=%s tamanho=%d origem=%s\n", nome, t.tamanho, origem)
	return OK
}

// compara o SHA-1; se conferir o .part vira o arquivo final, senão é apagado
func finalizar(origem string, t *Transferencia, hashCliente []byte) byte {
	t.arquivo.Close()
	t.arquivo = nil
	integro := bytes.Equal(hashCliente, t.sha.Sum(nil)) && t.recebidos == t.tamanho

	if integro {
		destino := filepath.Join(PASTA, t.nome)
		os.Remove(destino) // no Windows o Rename falha se o destino existir
		if err := os.Rename(t.temporario, destino); err != nil {
			log.Println("Erro ao renomear:", err)
			integro = false
		}
	} else {
		os.Remove(t.temporario)
	}
	t.statusFinal = OK
	resultado := "OK"
	if !integro {
		t.statusFinal = ERRO
		resultado = "ERRO"
	}
	t.esperado++

	log.Printf("FIM arquivo=%s tamanho=%d origem=%s checksum=%s\n", t.nome, t.recebidos, origem, resultado)
	return t.statusFinal
}
