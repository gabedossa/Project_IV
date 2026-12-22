package dao;

import model.Cliente;

public interface ClienteDAO extends GenericDAO<Cliente, Long> {

    /** Busca pela chave de negócio (CPF); devolve null se não encontrar. */
    Cliente buscaCliente(Long cpf);
}
