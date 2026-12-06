"""
============================================================================
Descrição: Servidor TCP de gerenciamento de filmes. As mensagens são
           codificadas com Protocol Buffers (filmes.proto). Cada mensagem
           no socket vai como: [4 bytes com o tamanho, big-endian][bytes do
           protobuf]. Usa a coleção "movies" da base sample_mflix do MongoDB.
           Oferece CRUD e listagem por ator e por categoria. Erros (id
           inexistente, campos vazios) voltam ao cliente na Resposta.
Autora: Victórya Carolina Guimarães da Luz
Data de criação: 01/12/2026
============================================================================
"""
import os
import re
import socketserver
import struct
from datetime import datetime

from bson import ObjectId
from pymongo import MongoClient

from filmes_pb2 import Filme, Requisicao, Resposta

PORTA = 7000
LIMITE = 20  # máximo de filmes devolvidos nas listagens


class ErroServico(Exception):
    """Erro que deve ser devolvido ao cliente (campo vazio, id inexistente...)."""


# ------------------------------------------------------- Socket + framing

def receber(sock):
    """Lê uma mensagem: 4 bytes de tamanho + bytes do protobuf. None se fechou."""
    cabecalho = ler_exato(sock, 4)
    if cabecalho is None:
        return None
    (tamanho,) = struct.unpack(">I", cabecalho)
    return ler_exato(sock, tamanho)


def ler_exato(sock, n):
    dados = b""
    while len(dados) < n:
        parte = sock.recv(n - len(dados))
        if not parte:
            return None
        dados += parte
    return dados


def enviar(sock, dados):
    sock.sendall(struct.pack(">I", len(dados)) + dados)


# ------------------------------------------------------------- Conversões

def ler_id(id_texto):
    id_texto = id_texto.strip()
    if not id_texto:
        raise ErroServico("id vazio")
    if not ObjectId.is_valid(id_texto):
        raise ErroServico(f"id inválido: {id_texto}")
    return ObjectId(id_texto)


def para_documento(f):
    """Valida os campos obrigatórios e converte Filme (protobuf) para documento."""
    if not f.title.strip():
        raise ErroServico("campo title vazio")
    if f.year <= 0:
        raise ErroServico("campo year vazio ou inválido")
    doc = {
        "title": f.title.strip(),
        "year": f.year,
        "runtime": f.runtime,
        "genres": list(f.genres),
        "cast": list(f.cast),
        "directors": list(f.directors),
        "countries": list(f.countries),
        "plot": f.plot,
        "fullplot": f.fullplot,
        "rated": f.rated,
        "type": f.type or "movie",
        "num_mflix_comments": f.num_mflix_comments,
        "lastupdated": datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
    }
    if f.released:
        try:
            doc["released"] = datetime.strptime(f.released, "%Y-%m-%d")
        except ValueError:
            raise ErroServico("released deve estar no formato AAAA-MM-DD")
    return doc


def para_filme(doc):
    """Converte o documento do MongoDB para Filme (protobuf)."""
    ano = doc.get("year")
    released = doc.get("released")
    return Filme(
        id=str(doc["_id"]),
        title=doc.get("title", ""),
        # na base Mflix alguns anos estão gravados como texto, então ignoramos esses
        year=int(ano) if isinstance(ano, (int, float)) else 0,
        runtime=int(doc.get("runtime") or 0),
        genres=doc.get("genres", []),
        cast=doc.get("cast", []),
        directors=doc.get("directors", []),
        countries=doc.get("countries", []),
        plot=doc.get("plot", ""),
        fullplot=doc.get("fullplot", ""),
        rated=doc.get("rated", ""),
        type=doc.get("type", ""),
        released=released.strftime("%Y-%m-%d") if released else "",
        num_mflix_comments=int(doc.get("num_mflix_comments") or 0),
        lastupdated=str(doc.get("lastupdated", "")),
    )


# -------------------------------------------------------------- Operações

def criar(req):
    doc = para_documento(req.filme)
    doc["_id"] = filmes.insert_one(doc).inserted_id
    return [para_filme(doc)]


def buscar(req):
    doc = filmes.find_one({"_id": ler_id(req.id)})
    if doc is None:
        raise ErroServico(f"filme {req.id} não existe")
    return [para_filme(doc)]


def atualizar(req):
    oid = ler_id(req.filme.id)
    doc = para_documento(req.filme)
    if filmes.replace_one({"_id": oid}, doc).matched_count == 0:
        raise ErroServico(f"filme {req.filme.id} não existe")
    doc["_id"] = oid
    return [para_filme(doc)]


def remover(req):
    if filmes.delete_one({"_id": ler_id(req.id)}).deleted_count == 0:
        raise ErroServico(f"filme {req.id} não existe")
    return []


def listar_por_ator(req):
    """Nome parcial e sem diferenciar maiúsculas ("hanks")."""
    nome = req.filtro.strip()
    if not nome:
        raise ErroServico("nome do ator vazio")
    return listar({"cast": {"$regex": re.escape(nome), "$options": "i"}})


def listar_por_categoria(req):
    """Nome exato do gênero, sem diferenciar maiúsculas ("drama")."""
    nome = req.filtro.strip()
    if not nome:
        raise ErroServico("nome da categoria vazio")
    return listar({"genres": {"$regex": f"^{re.escape(nome)}$", "$options": "i"}})


def listar(filtro):
    docs = filmes.find(filtro).sort("released", -1).limit(LIMITE)
    return [para_filme(d) for d in docs]


OPERACOES = {
    Requisicao.CRIAR: criar,
    Requisicao.BUSCAR: buscar,
    Requisicao.ATUALIZAR: atualizar,
    Requisicao.REMOVER: remover,
    Requisicao.LISTAR_POR_ATOR: listar_por_ator,
    Requisicao.LISTAR_POR_CATEGORIA: listar_por_categoria,
}


# ------------------------------------------------------------ Atendimento

class Atendimento(socketserver.BaseRequestHandler):
    """Atende um cliente: lê requisições até ele fechar a conexão."""

    def handle(self):
        print(f"Cliente conectado: {self.client_address}")
        while True:
            dados = receber(self.request)
            if dados is None:
                break
            req = Requisicao()
            req.ParseFromString(dados)  # bytes -> objeto (desserialização)
            nome_op = Requisicao.Operacao.Name(req.operacao)
            try:
                resp = Resposta(sucesso=True, filmes=OPERACOES[req.operacao](req))
                print(f"{nome_op}: ok")
            except ErroServico as e:
                resp = Resposta(sucesso=False, erro=str(e))
                print(f"{nome_op}: erro - {e}")
            except Exception as e:
                resp = Resposta(sucesso=False, erro=f"erro interno: {e}")
                print(f"{nome_op}: erro interno - {e}")
            enviar(self.request, resp.SerializeToString())  # objeto -> bytes
        print(f"Cliente desconectado: {self.client_address}")


if __name__ == "__main__":
    uri = os.environ.get("MONGO_URI", "mongodb://localhost:27017")
    mongo = MongoClient(uri, serverSelectionTimeoutMS=10000)
    mongo.admin.command("ping")  # falha logo se o MongoDB não estiver no ar
    filmes = mongo["sample_mflix"]["movies"]

    socketserver.ThreadingTCPServer.allow_reuse_address = True
    with socketserver.ThreadingTCPServer(("0.0.0.0", PORTA), Atendimento) as servidor:
        print(f"Servidor TCP de filmes na porta {PORTA}")
        servidor.serve_forever()
