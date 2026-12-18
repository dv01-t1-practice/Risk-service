# Risk service

Сервис расчётов DV01 Calc. Он хранит сценарии пользователей и их гипотетические сделки (облигация по ISIN, размер
позиции в штуках, риск-метрики) и считает для них DV01: на сколько рублей изменится стоимость позиции при росте
доходности на 1 базисный пункт. Формула учитывает модифицированную дюрацию и выпуклость:
DV01 = FV × (−D_mod × 0,0001 + ½ × C × 0,0001²), где FV — справедливая стоимость позиции в рублях. Результаты
считаются по сделке или по всему сценарию и сохраняются вместе с данными, из которых получены.

## Место в архитектуре

- Запросы приходят через API gateway, ID пользователя — в заголовке `X-User-Id`. Каждый видит только свои сценарии.
- Рыночные данные берутся у parsing service через Kafka: risk service пишет запрос в `parsing.requests` и получает
  снимок облигации из `parsing.results`. Пока снимка нет, сделка в статусе `PARSING`. Если снимок не пришёл за 10
  минут или облигацию не удалось снять, сделка получает статус `FAILED` с причиной.
- Полученные снимки кэшируются в своём Redis до конца дня по Москве, так как parsing service снимает облигацию не чаще
  раза в день. Без Redis сервис работает, просто запрашивает снимки снова.
- Своя база PostgreSQL: `scenario`, `hypothetical_trade`, `risk_metric`, `risk_metric_calculation_result`,
  `dv01_calculation_result`. Схему создаёт Flyway (`src/main/resources/database/migration`).

Схема всего проекта — в README репозитория
[documentation](https://gitlab.com/team-anonyms/dv01-calculation-module/documentation).

## API

Пути начинаются с `/api/v1`, gateway передаёт их без изменений. Документация — Swagger UI на `/q/swagger-ui`.

| Путь | Что делает |
|---|---|
| `GET`, `POST`, `PUT`, `DELETE /scenario` | сценарии пользователя: список по страницам (`page`, `size` до 100), создание, переименование, удаление |
| `GET`, `POST`, `PUT`, `DELETE /hypothetical-trade` | сделки сценария (`scenarioId`), их ISIN и размер позиции |
| `PUT /risk-metric` | риск-метрики сделки (`hypotheticalTradeId`), сейчас это только `DV01` |
| `POST /calculator/hypothetical-trade`, `POST /calculator/scenario` | запуск расчёта сделки или всего сценария (ID в теле) |
| `GET /calculator/result/risk-metric/...` | статусы и результаты расчётов сценария или сделки |

Ввод проверяется до обращения к базе, на ошибку приходит 400 с `message` и `probableSolution`:
- ISIN — 12 символов (2 буквы страны, 9 букв или цифр и контрольная цифра), контрольная цифра должна совпадать;
- размер позиции — целое число от 1 до 2 147 483 647;
- название сценария — от 1 до 100 символов. Повтор названия у того же пользователя даёт 409.

## Локальный запуск

Нужны JDK 25, Maven 3.9 и Docker.

1. Запустите инфраструктуру из репозитория documentation (как заполнить его `.env` — в его README):
   ```bash
   docker compose up -d risk-db risk-redis kafka-init
   ```
   Для расчётов нужен ещё parsing service: запустите его образ (`docker compose up -d parsing-service`) или его
   dev-режим по README parsing-service.
2. Создайте в корне этого репозитория файл `.env`: Quarkus читает его при запуске, а git его игнорирует.
   ```properties
   QUARKUS_HTTP_PORT=8082
   POSTGRES_DB=jdbc:postgresql://localhost:5441/risk_db
   POSTGRES_USER=postgres
   POSTGRES_PASSWORD=admin
   REDIS_URL=redis://localhost:6391
   REDIS_PASSWORD=admin
   KAFKA_BOOTSTRAP_SERVERS=localhost:9094
   ```
   Пароли должны совпадать с `.env` репозитория documentation (по умолчанию `admin`). Порт 8082 — адрес risk service,
   который gateway в dev-режиме использует по умолчанию.
3. Запустите сервис в dev-режиме, он подхватывает изменения кода без перезапуска:
   ```bash
   mvn quarkus:dev
   ```
   При первом запуске Flyway создаст таблицы. Swagger UI — http://localhost:8082/q/swagger-ui. При запросах напрямую,
   без gateway, передавайте заголовок `X-User-Id` с любым UUID: это ID пользователя.

## Тесты

```bash
mvn test
```

Нужен запущенный Docker: интеграционные тесты (`*IntegrationTest`) поднимают PostgreSQL и Kafka через
Testcontainers. Redis тестам не нужен: без него снимки не кэшируются и запрашиваются снова. В CI Docker даёт сервис
`docker:27-dind` задачи тестов.

## CI/CD

`.gitlab-ci.yml`:
- на merge request и на `main` запускаются тесты;
- на `main` собирается нативный образ (Mandrel) и публикуется в Docker Hub как
  `kekishev/stock-calculator-risk-metric-service:latest`;
- затем на сервере выполняются `docker compose pull risk-service` и `docker compose up -d --no-deps risk-service`.

Переменные GitLab для пайплайна описаны в README репозитория documentation.
