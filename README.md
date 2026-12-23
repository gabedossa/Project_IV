# Cadastro Cliente / Produto / Venda

Projeto de estudo (curso EBAC) para praticar acesso a banco de dados com **JPA** (Jakarta Persistence, implementação **Hibernate**) em Java, aplicando o padrão **DAO** (Data Access Object) sobre um schema PostgreSQL com relacionamento N:N entre vendas e produtos.

A versão anterior (módulo 30) usava **JDBC puro** com annotations próprias (`@Tabela`, `@ColunaTabela`, `@TipoChave`); agora as entidades são mapeadas com as annotations do JPA e os DAOs usam `EntityManager` no lugar de `Connection`/`PreparedStatement`.

## Sumário

- [Visão geral](#visão-geral)
- [Tecnologias](#tecnologias)
- [Modelo de dados](#modelo-de-dados)
- [Estrutura do projeto](#estrutura-do-projeto)
- [Arquitetura (camadas)](#arquitetura-camadas)
- [Configuração do banco de dados](#configuração-do-banco-de-dados)
- [Como rodar](#como-rodar)
- [Testes](#testes)
- [Observações e limitações conhecidas](#observações-e-limitações-conhecidas)

## Visão geral

O projeto trabalha com quatro entidades:

- **Cliente** — cadastro de clientes (nome, CPF, telefone, endereço, e-mail, data de nascimento e quantidade de compras).
- **Produto** — cadastro de produtos (código, nome, descrição, marca, valor de venda, valor de compra e se está disponível).
- **Venda** — uma venda para um cliente, com código, data, status (`INICIADA`, `CONCLUIDA`, `CANCELADA`) e valor total.
- **ProdutoQuantidade** — cada item da venda: o produto, a quantidade e o valor total do item. Resolve o relacionamento N:N entre `Venda` e `Produto`.

A própria `Venda` concentra a regra de negócio: `adicionarProduto` soma no item existente quando o produto já está na venda, `removerProduto` diminui ou retira o item, e o valor total é recalculado a cada mudança. Uma venda `CONCLUIDA` não pode mais ser alterada.

Cada entidade é uma classe `@Entity` em `model`. `Cliente`, `Produto` e `Venda` têm uma interface DAO e uma implementação JPA em `dao`, ambas construídas sobre um DAO genérico (`GenericDAO<T, E>` / `GenericJpaDAO<T, E>`) que concentra o CRUD; os itens (`ProdutoQuantidade`) são gravados, atualizados e excluídos junto com a venda, pelo `cascade` do mapeamento.

## Tecnologias

- **Java 25** (JRE_CONTAINER do `.classpath`)
- **JPA 3.1** (`jakarta.persistence-api`) com **Hibernate ORM 6.6** como implementação
- **PostgreSQL**, via driver JDBC `postgresql-42.7.13` (usado pelo Hibernate por baixo)
- **JUnit 5** (Jupiter) para os testes
- **Mockito 5** (mock maker inline) para os testes unitários dos DAOs
- Projeto **Eclipse** (`.project` / `.classpath`), sem Maven/Gradle — as dependências são referenciadas diretamente como `.jar` no classpath

## Modelo de dados

```sql
-- Cliente
CREATE TABLE tb_cliente (
    id BIGSERIAL PRIMARY KEY,
    nome VARCHAR(100) NOT NULL,
    cpf BIGINT NOT NULL UNIQUE,
    tel BIGINT,
    endereco VARCHAR(100),
    numero INT,
    cidade VARCHAR(50),
    estado VARCHAR(50),
    email VARCHAR(150),
    qtd_compras INT NOT NULL DEFAULT 0,
    data_nascimento DATE
);

-- Produto
CREATE TABLE tb_produto (
    id BIGSERIAL PRIMARY KEY,
    codigo VARCHAR(50) NOT NULL UNIQUE,
    nome VARCHAR(100) NOT NULL,
    descricao VARCHAR(255),
    valor NUMERIC(10,2) NOT NULL,
    valor_compra NUMERIC(10,2),
    disponivel BOOLEAN NOT NULL DEFAULT TRUE,
    marca VARCHAR(50)
);

-- Venda
CREATE TABLE tb_venda (
    id BIGSERIAL PRIMARY KEY,
    codigo VARCHAR(50) NOT NULL UNIQUE,
    id_cliente_fk BIGINT NOT NULL REFERENCES tb_cliente(id) ON DELETE RESTRICT,
    valor_total NUMERIC(10,2) NOT NULL DEFAULT 0,
    data_venda TIMESTAMPTZ NOT NULL,
    status_venda VARCHAR(20) NOT NULL
);

-- Itens da venda: resolve o N:N entre venda e produto
CREATE TABLE tb_produto_quantidade (
    id BIGSERIAL PRIMARY KEY,
    id_venda_fk BIGINT NOT NULL REFERENCES tb_venda(id) ON DELETE CASCADE,
    id_produto_fk BIGINT NOT NULL REFERENCES tb_produto(id) ON DELETE RESTRICT,
    quantidade INT NOT NULL CHECK (quantidade > 0),
    valor_total NUMERIC(10,2) NOT NULL
);
```

Se o banco ainda tem as tabelas da versão anterior (módulo 29), apague-as antes de rodar o script acima:

```sql
DROP TABLE IF EXISTS item_pedido, pedido, cliente, produto;
```

Se as tabelas `tb_cliente`/`tb_produto` já existiam antes das colunas mais novas, basta adicioná-las (o `IF NOT EXISTS` pula as que já estiverem lá):

```sql
ALTER TABLE tb_cliente ADD COLUMN IF NOT EXISTS qtd_compras INT NOT NULL DEFAULT 0;
ALTER TABLE tb_cliente ADD COLUMN IF NOT EXISTS data_nascimento DATE;
ALTER TABLE tb_produto ADD COLUMN IF NOT EXISTS valor_compra NUMERIC(10,2);
ALTER TABLE tb_produto ADD COLUMN IF NOT EXISTS marca VARCHAR(50);
```

Pontos importantes do schema:

- `tb_cliente.cpf` é a chave de negócio do cliente (`unique` no `@Column`) e é usada na busca; `tel`, endereço, `numero`, `cidade`, `estado` e `email` são opcionais.
- `tb_produto.codigo` e `tb_venda.codigo` são as chaves de negócio de produto e venda.
- `tb_cliente.qtd_compras` guarda quantas compras o cliente já fez; começa em `0`, tanto no banco quanto no model `Cliente`.
- `tb_cliente.data_nascimento` e `tb_produto.marca` são opcionais.
- `tb_produto.valor_compra` é quanto a loja pagou pelo produto (o custo); `valor` é o preço de venda. É opcional.
- `tb_produto.disponivel` indica se o produto está ativo para venda; o padrão é `TRUE`, tanto no banco quanto no model `Produto`.
- `tb_venda.status_venda` guarda o nome do enum `Venda.Status` (`@Enumerated(EnumType.STRING)`). Se a venda for cadastrada sem data ou sem status, o DAO usa a data atual e `INICIADA`.
- Excluir uma `Venda` remove seus itens: o JPA apaga os itens antes da venda (`cascade = ALL`), e o banco também garante isso (`ON DELETE CASCADE`).
- Excluir um `Produto` que está em alguma venda, ou um `Cliente` que tem venda, é bloqueado pelo banco (`ON DELETE RESTRICT`).
- `tb_produto_quantidade.valor_total` guarda o valor do item no momento da venda, já que `tb_produto.valor` pode mudar depois.

## Estrutura do projeto

```text
src/main/java/
├── model/
│   ├── Persistente.java       (interface: getId/setId)
│   ├── Cliente.java           (@Entity → tb_cliente)
│   ├── Produto.java           (@Entity → tb_produto)
│   ├── Venda.java             (@Entity → tb_venda, com as regras de adicionar/remover produtos)
│   └── ProdutoQuantidade.java (@Entity → tb_produto_quantidade: item da venda)
├── dao/
│   ├── GenericDAO.java        (interface genérica do CRUD: GenericDAO<T, E>)
│   ├── GenericJpaDAO.java     (CRUD genérico com JPA: EntityManager + transação)
│   ├── ClienteDAO.java        (interface)
│   ├── ClienteDaoImpl.java
│   ├── ProdutoDAO.java        (interface)
│   ├── ProdutoDaoImpl.java
│   ├── VendaDAO.java          (interface)
│   └── VendaDaoImpl.java      (grava venda + itens na mesma transação)
└── factory/
    └── JpaUtil.java           (cria e guarda o EntityManagerFactory)

src/main/resources/
└── META-INF/
    └── persistence.xml        (unidade de persistência "cadastroPU")

src/test/java/factory/
└── JpaUtilTest.java                 (criação/fechamento da fábrica, com Persistence mockado)

src/test/java/model/
├── MapeamentoJpaTest.java           (confere as annotations JPA contra o schema)
├── ClienteTest.java                 (valores iniciais e getters/setters)
├── ProdutoTest.java                 (valores iniciais e getters/setters)
├── ProdutoQuantidadeTest.java       (cálculo de quantidade e valor total do item)
└── VendaTest.java                   (regras de negócio da venda)

src/test/java/dao/
├── ClienteDaoImplTest.java          (integração)
├── ClienteDaoImplUnitTest.java      (unitário, com mocks)
├── ProdutoDaoImplTest.java          (integração)
├── ProdutoDaoImplUnitTest.java      (unitário, com mocks)
├── VendaDaoImplTest.java            (integração)
└── VendaDaoImplUnitTest.java        (unitário, com mocks)

src/test/resources/
└── mockito-extensions/
    └── org.mockito.plugins.MockMaker   (ativa o inline mock maker do Mockito)
```

## Arquitetura (camadas)

- **model** — as entidades JPA: `@Entity` e `@Table` (tabela), `@Id` + `@GeneratedValue(strategy = IDENTITY)` (id gerado pelo `BIGSERIAL` do PostgreSQL) e `@Column` (coluna, tamanho, `nullable`, `unique`). Os relacionamentos:
  - `Venda.cliente` — `@ManyToOne` com `@JoinColumn(name = "id_cliente_fk")`.
  - `Venda.produtos` — `@OneToMany(mappedBy = "venda", cascade = ALL, orphanRemoval = true)`: gravar, atualizar ou excluir a venda faz o mesmo com os itens, e um item tirado do conjunto é apagado do banco.
  - `ProdutoQuantidade.venda` e `ProdutoQuantidade.produto` — `@ManyToOne` com `id_venda_fk` e `id_produto_fk`. O item é o lado dono da relação com a venda, então `Venda.adicionarProduto` liga cada item novo à venda.
- **dao** — organizado em cima de generics:
  - `GenericDAO<T extends Persistente, E extends Serializable>` — interface com o CRUD comum: `cadastrar`, `atualizar`, `consultar(id)`, `buscatodos` e `excluir`. `T` é a entidade e `E` o tipo do id.
  - `GenericJpaDAO<T, E>` — implementação JPA desse CRUD, escrita uma vez só para todas as entidades. Recebe a classe da entidade no construtor (`Cliente.class`, por exemplo) e a usa no `em.find(classe, id)` e na JPQL do `buscatodos` (`SELECT e FROM <Entidade> e`). Cada operação abre um `EntityManager`, executa e fecha; as que gravam rodam numa transação (`begin`/`commit`, com `rollback` se der erro).
  - `ClienteDAO extends GenericDAO<Cliente, Long>` (e o mesmo para `ProdutoDAO` e `VendaDAO`) — cada interface só acrescenta a busca pela sua chave de negócio. Os `*DaoImpl` estendem `GenericJpaDAO` e implementam só essa busca.
  - `VendaDaoImpl` sobrescreve `cadastrar`/`atualizar` (para preencher data/status padrão e ligar os itens à venda) e `consultar`/`buscatodos` (para trazer cliente e itens junto, com `JOIN FETCH`).
- **factory.JpaUtil** — cria um único `EntityManagerFactory` para a aplicação (é caro de criar) a partir do `persistence.xml`, com URL/usuário/senha vindos das variáveis de ambiente. `JpaUtil.fechar()` fecha a fábrica ao encerrar a aplicação.

Cada `*DaoImpl` tem dois construtores: o padrão usa `JpaUtil.getEntityManagerFactory()`, e o outro recebe um `EntityManagerFactory` (é o que os testes unitários usam para passar um mock).

Métodos expostos por cada DAO:

| DAO | Métodos |
| --- | --- |
| `GenericDAO<T, E>` (todos herdam) | `cadastrar`, `atualizar`, `consultar(id)`, `buscatodos`, `excluir` |
| `ClienteDAO` | + `buscaCliente(cpf)` |
| `ProdutoDAO` | + `buscaProduto(codigo)` |
| `VendaDAO` | + `buscaVenda(codigo)` |

Retorno dos métodos: `cadastrar` devolve o id gerado (e também o preenche no objeto); `atualizar` e `excluir` devolvem `1` quando o registro existe e `0` quando não existe nenhum com aquele id. `consultar(id)` e as buscas por chave devolvem `null` quando não encontram.

Sobre o `VendaDaoImpl`:

- `cadastrar` faz `persist` da venda; o `cascade` grava todos os itens na mesma transação e preenche os ids gerados na venda e nos itens.
- `atualizar` faz `merge` da venda, também numa transação: itens novos são inseridos, alterados são atualizados e os que saíram do conjunto são apagados (`orphanRemoval`).
- `buscaVenda` e `buscatodos` usam `JOIN FETCH` para trazer, numa consulta só, a venda com o `Cliente` e os itens com seus `Produto` — assim tudo fica carregado mesmo depois que o `EntityManager` é fechado.

## Configuração do banco de dados

A unidade de persistência `cadastroPU` fica em [`persistence.xml`](src/main/resources/META-INF/persistence.xml) (provider Hibernate e lista de entidades). A conexão é resolvida em [`JpaUtil`](src/main/java/factory/JpaUtil.java) a partir de variáveis de ambiente, com valores padrão para desenvolvimento local:

| Variável | Padrão | Uso |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:15432/postgres` | `jakarta.persistence.jdbc.url` |
| `DB_USER` | `postgres` | `jakarta.persistence.jdbc.user` |
| `DB_PASSWORD` | `<defina-via-variavel-de-ambiente>` | `jakarta.persistence.jdbc.password` |
| `DB_DDL` | *(vazio = `none`)* | `hibernate.hbm2ddl.auto` |

Por padrão o Hibernate **não mexe no schema** (`hbm2ddl.auto = none`): as tabelas vêm do script SQL acima. Para o Hibernate conferir o schema na inicialização use `DB_DDL=validate`; para ele criar/alterar as tabelas sozinho use `DB_DDL=update` (nesse caso as regras `ON DELETE CASCADE`/`RESTRICT` e o `CHECK` da quantidade não são criadas — prefira o script). Para ver o SQL gerado, mude `hibernate.show_sql` para `true` no `persistence.xml`.

Para usar outro banco, defina as variáveis de ambiente antes de rodar a aplicação/testes, por exemplo:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/meubanco"
$env:DB_USER = "meu_usuario"
$env:DB_PASSWORD = "minha_senha"
```

Antes de usar, crie as tabelas no banco executando o SQL da seção [Modelo de dados](#modelo-de-dados).

## Como rodar

O projeto foi criado no Eclipse (sem Maven/Gradle). O classpath (`.classpath`) referencia os `.jar` do driver PostgreSQL e do JUnit 5 diretamente pelo caminho local da máquina onde foi criado — ajuste esses caminhos (ou importe o projeto e adicione as bibliotecas pela IDE) caso rode em outra máquina:

- Driver JDBC: `postgresql-42.7.13.jar` (o `.classpath` aponta para a cópia do repositório local do Maven, `~/.m2/repository/org/postgresql/postgresql/42.7.13/`)
- JPA / Hibernate (todos em `~/.m2/repository`): `jakarta.persistence-api-3.1.0`, `hibernate-core-6.6.53.Final` e as dependências dele — `hibernate-commons-annotations-7.0.3.Final`, `jakarta.transaction-api-2.0.1`, `jboss-logging-3.5.3.Final`, `jandex-3.2.0`, `classmate-1.7.0`, `byte-buddy-1.17.8`, `jakarta.inject-api-2.0.1`, `antlr4-runtime-4.13.2`, `jakarta.xml.bind-api-4.0.2`, `jaxb-runtime-4.0.5`, `jaxb-core-4.0.5`, `txw2-4.0.5`, `istack-commons-runtime-4.1.2`, `jakarta.activation-api-2.1.3`, `angus-activation-2.0.2`
- JUnit 5: `junit-jupiter-api`, `junit-jupiter-engine`, `junit-platform-commons`, `junit-platform-engine`, `junit-platform-launcher`, `org.apiguardian.api`, `org.opentest4j`
- Mockito 5 (só para os testes unitários): `mockito-core`, `mockito-junit-jupiter`, `byte-buddy-agent`, `objenesis` (o `byte-buddy` é o mesmo do Hibernate)

A pasta `src/main/resources` está no `.classpath` como pasta de código-fonte: é ela que leva o `META-INF/persistence.xml` para o classpath. Sem ela, o `Persistence.createEntityManagerFactory` não encontra a unidade `cadastroPU`.

Para importar:

1. Abra o Eclipse → `File > Open Projects from File System...` → selecione a pasta do projeto.
2. Garanta que um JDK 25 está configurado (é o que o `.classpath` declara; ajuste o `JRE_CONTAINER` se sua máquina só tiver outra versão instalada).
3. Ajuste as bibliotecas externas do `.classpath` se os `.jar` não estiverem nos mesmos caminhos.

## Testes

Todos os testes usam **JUnit 5**. São 91 testes em 12 classes:

| Grupo | Classes | Precisa de banco? |
| --- | --- | --- |
| Entidades | `MapeamentoJpaTest`, `ClienteTest`, `ProdutoTest`, `ProdutoQuantidadeTest`, `VendaTest` | Não |
| Fábrica JPA | `JpaUtilTest` | Não (mocka o `Persistence`) |
| DAOs — unitários | `ClienteDaoImplUnitTest`, `ProdutoDaoImplUnitTest`, `VendaDaoImplUnitTest` | Não (mocka o `EntityManager`) |
| DAOs — integração | `ClienteDaoImplTest`, `ProdutoDaoImplTest`, `VendaDaoImplTest` | **Sim** |

- **Testes das entidades** — `MapeamentoJpaTest` confere, por reflection, as annotations JPA (tabelas, colunas, ids gerados, chaves únicas, relacionamentos, cascade e enum gravado pelo nome); `ClienteTest` e `ProdutoTest` conferem os valores iniciais (`qtdCompras = 0`, `disponivel = true`) e os getters/setters; `VendaTest` e `ProdutoQuantidadeTest` conferem os cálculos de quantidade e valor total e o bloqueio de alteração em venda concluída.
- **Teste da fábrica** (`JpaUtilTest`) — mocka o `Persistence` para conferir que o `EntityManagerFactory` é criado uma vez só e reaproveitado, que `fechar()` o fecha e que as propriedades de conexão são montadas.
- **Testes de integração dos DAOs** (`ClienteDaoImplTest`, `ProdutoDaoImplTest`, `VendaDaoImplTest`) — usam o Hibernate de verdade contra um banco real (via `JpaUtil`), cadastram registros de teste (com códigos via `UUID` e CPFs aleatórios) e os removem no `@AfterEach`. **Exigem** um banco PostgreSQL acessível com as tabelas já criadas (seção [Modelo de dados](#modelo-de-dados)). `VendaDaoImplTest` também cria o cliente e os produtos da venda, e comprova que o banco bloqueia a exclusão de um produto que está numa venda.
- **Testes unitários dos DAOs** (`ClienteDaoImplUnitTest`, `ProdutoDaoImplUnitTest`, `VendaDaoImplUnitTest`) — **não tocam em banco nenhum**. Passam um `EntityManagerFactory` mockado no construtor do DAO e verificam — passando pelo código do `GenericJpaDAO` — a chamada certa (`persist`, `merge`, `remove`, `find`), a JPQL e os parâmetros das consultas, o `begin`/`commit` da transação, o `rollback` quando algo falha, e que o `EntityManager` é sempre fechado.

Para rodar os testes de integração sem mexer no banco do dia a dia, aponte `DB_URL`/`DB_USER`/`DB_PASSWORD` para um banco de testes com as tabelas criadas.

O `JpaUtilTest` usa `mockStatic`, que exige o *inline mock maker* do Mockito, habilitado pelo arquivo [`src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker`](src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker) (conteúdo: `mock-maker-inline`).

Rode pelos utilitários de teste do Eclipse (clique direito na classe/pacote → `Run As > JUnit Test`) ou via linha de comando com `javac`/`java` apontando para os `.jar` listados acima e para o JUnit Platform Launcher.

## Observações e limitações conhecidas

- O Hibernate usa o pool de conexões embutido dele, que avisa no log que não é para produção (`HHH10001002`). Para fins didáticos é suficiente; em produção use um pool de verdade (por exemplo HikariCP, com `hibernate-hikaricp`).
- Cada operação de DAO abre e fecha seu próprio `EntityManager`, então os objetos devolvidos pelos DAOs ficam *detached*. Por isso as buscas de venda usam `JOIN FETCH`: sem ele, acessar `venda.getProdutos()` depois da busca daria `LazyInitializationException`.
- As interfaces DAO mantiveram a assinatura da versão JDBC (`Integer` em `cadastrar`/`atualizar`/`excluir`). Os erros do banco agora chegam como exceções não checadas do JPA (`PersistenceException` e subclasses), por isso os métodos não declaram mais `throws Exception`.
- As credenciais padrão (`postgres` / `<defina-via-variavel-de-ambiente>`) servem apenas para desenvolvimento local; sempre sobrescreva via variáveis de ambiente em qualquer outro ambiente.
