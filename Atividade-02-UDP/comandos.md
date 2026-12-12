# Q.1 - rodar servidor e dois clientes em terminais diferentes
go run ./questao_01/servidor
go run ./questao_01/cliente alice 5001
go run ./questao_01/cliente bob 5002

# Q.2 - servidor UDP e cliente enviando um arquivo
go run ./questao_02/servidor
go run ./questao_02/cliente caminho/do/arquivo.pdf