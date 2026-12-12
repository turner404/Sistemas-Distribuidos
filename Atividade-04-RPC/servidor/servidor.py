"""
============================================================================
Descrição: Servidor gRPC de gerenciamento de filmes. Usa a coleção "movies"
           da base sample_mflix do MongoDB. Oferece CRUD e listagem de
           filmes por ator e por categoria (gênero). Os erros (id
           inexistente, campos vazios) são devolvidos ao cliente como
           status do gRPC (NOT_FOUND, INVALID_ARGUMENT).
Autora: Victórya Carolina Guimarães da Luz
Data de criação: 15/11/2026
============================================================================
"""
import os
import re
from concurrent import futures
from datetime import datetime

import grpc
from bson import ObjectId
from pymongo import MongoClient

import filmes_pb2
import filmes_pb2_grpc

PORTA = 50051
LIMITE = 20  # máximo de filmes devolvidos nas listagens


# ------------------------------------------------------------- Conversões

def ler_id(id_texto, context):
    """Valida o id recebido e converte para ObjectId (ou aborta com erro)."""
    id_texto = id_texto.strip()
    if not id_texto:
        context.abort(grpc.StatusCode.INVALID_ARGUMENT, "id vazio")
    if not ObjectId.is_valid(id_texto):
        context.abort(grpc.StatusCode.INVALID_ARGUMENT, f"id inválido: {id_texto}")
    return ObjectId(id_texto)


def para_documento(f, context):
    """Valida os campos obrigatórios e converte a mensagem gRPC para o documento."""
    if not f.title.strip():
        context.abort(grpc.StatusCode.INVALID_ARGUMENT, "campo title vazio")
    if f.year <= 0:
        context.abort(grpc.StatusCode.INVALID_ARGUMENT, "campo year vazio ou inválido")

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
            context.abort(grpc.StatusCode.INVALID_ARGUMENT,
                          "released deve estar no formato AAAA-MM-DD")
    return doc


def para_mensagem(doc):
    """Converte o documento do MongoDB para a mensagem gRPC."""
    ano = doc.get("year")
    released = doc.get("released")
    return filmes_pb2.Filme(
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


# ---------------------------------------------------------------- Serviço

class FilmeService(filmes_pb2_grpc.FilmeServiceServicer):

    def __init__(self, colecao):
        self.filmes = colecao

    # ------------------------------------------------------------ CRUD

    def Criar(self, request, context):
        doc = para_documento(request, context)
        doc["_id"] = self.filmes.insert_one(doc).inserted_id
        print(f"Criar: {doc['title']} ({doc['_id']})")
        return para_mensagem(doc)

    def Buscar(self, request, context):
        oid = ler_id(request.id, context)
        doc = self.filmes.find_one({"_id": oid})
        if doc is None:
            context.abort(grpc.StatusCode.NOT_FOUND, f"filme {request.id} não existe")
        print(f"Buscar: {request.id}")
        return para_mensagem(doc)

    def Atualizar(self, request, context):
        oid = ler_id(request.id, context)
        doc = para_documento(request, context)
        # substitui o documento inteiro pelos novos valores
        res = self.filmes.replace_one({"_id": oid}, doc)
        if res.matched_count == 0:
            context.abort(grpc.StatusCode.NOT_FOUND, f"filme {request.id} não existe")
        doc["_id"] = oid
        print(f"Atualizar: {request.id}")
        return para_mensagem(doc)

    def Remover(self, request, context):
        oid = ler_id(request.id, context)
        res = self.filmes.delete_one({"_id": oid})
        if res.deleted_count == 0:
            context.abort(grpc.StatusCode.NOT_FOUND, f"filme {request.id} não existe")
        print(f"Remover: {request.id}")
        return filmes_pb2.Vazio()

    # ------------------------------------------------------- Listagens

    def ListarPorAtor(self, request, context):
        """Nome parcial e sem diferenciar maiúsculas ("hanks")."""
        nome = request.nome.strip()
        if not nome:
            context.abort(grpc.StatusCode.INVALID_ARGUMENT, "nome do ator vazio")
        print(f"ListarPorAtor: {nome}")
        return self.listar({"cast": {"$regex": re.escape(nome), "$options": "i"}})

    def ListarPorCategoria(self, request, context):
        """Nome exato do gênero, sem diferenciar maiúsculas ("drama")."""
        nome = request.nome.strip()
        if not nome:
            context.abort(grpc.StatusCode.INVALID_ARGUMENT, "nome da categoria vazio")
        print(f"ListarPorCategoria: {nome}")
        return self.listar({"genres": {"$regex": f"^{re.escape(nome)}$", "$options": "i"}})

    def listar(self, filtro):
        """Busca até LIMITE filmes que atendem ao filtro, do mais novo ao mais antigo."""
        docs = self.filmes.find(filtro).sort("released", -1).limit(LIMITE)
        return filmes_pb2.ListaFilmes(filmes=[para_mensagem(d) for d in docs])


# ------------------------------------------------------------------- main

def main():
    uri = os.environ.get("MONGO_URI", "mongodb://localhost:27017")
    mongo = MongoClient(uri, serverSelectionTimeoutMS=10000)
    mongo.admin.command("ping")  # falha logo se o MongoDB não estiver no ar
    colecao = mongo["sample_mflix"]["movies"]

    servidor = grpc.server(futures.ThreadPoolExecutor(max_workers=10))
    filmes_pb2_grpc.add_FilmeServiceServicer_to_server(FilmeService(colecao), servidor)
    servidor.add_insecure_port(f"[::]:{PORTA}")
    servidor.start()
    print(f"Servidor gRPC de filmes na porta {PORTA}")
    servidor.wait_for_termination()


if __name__ == "__main__":
    main()
