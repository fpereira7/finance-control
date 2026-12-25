# finance-control

API de controle financeiro construída com Spring Boot.

## Stack

- Java 21
- Spring Boot 4
- Spring Web
- Spring Data JPA
- Spring Security (JWT)
- PostgreSQL
- Flyway
- Bean Validation
- Maven
- JUnit 5
- Mockito

## Arquitetura

```
Controller → Service → Repository → Database
```

Pacotes:

| Pacote | Responsabilidade |
|--------|------------------|
| `controller` | Endpoints HTTP (DTO) |
| `service` | Regras de negócio |
| `repository` | Acesso a dados |
| `entity` | Persistência |
| `dto` | Request/response da API |
| `mapper` | Entity ↔ DTO |
| `exception` | Exceções e handlers |
| `configuration` | Configurações Spring |
| `security` | JWT e usuário autenticado |

Entity não é usada como request/response da API.

## Pré-requisitos

- JDK 21+
- Docker Desktop

## Banco de dados (Docker)

```bash
docker compose up -d
```

PostgreSQL em `localhost:5433`, banco `finance_control` (usuário/senha: `postgres`/`postgres`).

### Testar com dados de produção

`scripts/copy-prod-to-local.sh` troca o banco local por uma cópia da produção, com usuários e senhas. O login local passa a ser o mesmo da produção. A produção só é lida, e o destino é sempre o container `finance-control-db`.

Na primeira vez, crie `~/.config/finance-control/prod-db.env` com permissão 600, sem aspas nos valores:

```
PGHOST=<host do pooler do Supabase>
PGPORT=5432
PGDATABASE=postgres
PGSSLMODE=require
PGUSER=<SPRING_DATASOURCE_USERNAME do Render>
PGPASSWORD=<SPRING_DATASOURCE_PASSWORD do Render>
```

Fluxo de cada mudança:

1. Pare o backend local e rode `./scripts/copy-prod-to-local.sh`.
2. Ligue o backend na branch nova. As migrações novas rodam sobre a cópia.
3. Valide em `http://localhost:4200`.
4. Publique o backend e depois o frontend.

O banco anterior vira `finance_control_backup`, substituído a cada cópia. O da primeira cópia recebe a data no nome e não é apagado.

## Autenticação

Endpoints públicos:

- `POST /api/auth/register` — body: `{ "email", "password", "name?" }`
- `POST /api/auth/login` — body: `{ "email", "password" }`

Resposta: `{ accessToken, tokenType, expiresIn, user }`.

Demais rotas `/api/**` exigem header:

```http
Authorization: Bearer <accessToken>
```

### Variáveis JWT

| Propriedade | Env | Padrão local |
|-------------|-----|--------------|
| `app.jwt.secret` | `APP_JWT_SECRET` | valor de desenvolvimento (trocar fora do local) |
| `app.jwt.expiration-ms` | `APP_JWT_EXPIRATION_MS` | `3600000` (1h) |

### Migration de dados existentes (V6)

A migration `V6__add_users_and_ownership.sql`:

1. Cria a tabela `users`
2. Insere o usuário `migration@local` com senha `ChangeMe123!`
3. Atribui esse usuário a salários, despesas e imports já existentes
4. Torna `user_id` obrigatório e ajusta unicidade de import por usuário

Em ambientes com dados reais, altere a senha ou migre esses registros para uma conta definitiva.

## Contas fixas

`/api/recurring-expenses` guarda o cadastro da conta (`endMonth` nulo = sem fim). Os lançamentos mensais são criados quando o mês é consultado em despesas ou no resumo, até 24 meses à frente. Não há agendador, porque a API pode estar hibernando na virada do mês.

- `PUT` e `DELETE` em `/api/monthly-expenses/{id}` aceitam `?scope=THIS` (padrão) ou `?scope=THIS_AND_FUTURE`
- `PATCH /api/recurring-expenses/{id}/end` encerra a conta ou remove o fim
- Meses já pagos não são alterados pelas operações em série

## Visão anual

`GET /api/annual-summary?year=2026` devolve os totais do ano, os 12 meses, as rendas por tipo e empresa e os gastos por categoria. Meses futuros vêm com `forecast: true` e ficam fora dos totais e médias. O cartão conta no mês da fatura.

A categoria de um lançamento do cartão é calculada na leitura: regra do usuário, depois palavras-chave (`CardTransactionClassifier`), depois `OTHER`. `PUT /api/card-category-rules` com `{ "merchantKey", "category" }` define a categoria de um estabelecimento para todos os lançamentos, antigos e futuros.

## Executar a API

```bash
./mvnw spring-boot:run
```

## Deploy (Render)

A API sobe como Web Service Docker. Arquivos: `Dockerfile`, `render.yaml`.

Variáveis de ambiente em produção:

| Variável | Obrigatória | Notas |
|----------|-------------|--------|
| `SPRING_DATASOURCE_URL` | sim | JDBC Postgres (`?sslmode=require` no Supabase) |
| `SPRING_DATASOURCE_USERNAME` | sim | |
| `SPRING_DATASOURCE_PASSWORD` | sim | |
| `APP_JWT_SECRET` | sim | mínimo 32 caracteres; não use o default de dev |
| `APP_JWT_EXPIRATION_MS` | não | padrão `3600000` |
| `APP_CORS_ORIGINS` | sim em produção | só a URL do frontend publicado (ex.: `https://seu-app.vercel.app`). Local usa `http://localhost:4200` |
| `PORT` | injetada pelo Render | a API escuta `0.0.0.0:$PORT` |

Health check: `GET /health`.

Blueprint no Dashboard: [criar a partir do repo](https://dashboard.render.com/blueprint/new?repo=https://github.com/fpereira7/finance-control)

## Frontend (Angular)

```bash
cd frontend
npm start
```

Abre em `http://localhost:4200` (repositório separado). O front ainda precisa integrar o login JWT.

## Testes

```bash
./mvnw test
```
