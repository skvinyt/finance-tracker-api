# Finance Tracker API (Core Service)

Основной сервис системы учёта личных финансов. Отвечает за счета, проводки, переводы средств, отчёты и отправку событий в notification-service.

## Стек технологий
* **Java 21**, **Spring Boot 4.2.0**
* **PostgreSQL**, **Flyway** (миграции, `ddl-auto=validate`)
* **Spring Data JPA / Hibernate**
* **Spring Events + `@Async`**
* **Resilience4j** (Circuit Breaker и fallback для уведомлений)
* **JUnit 5, Mockito, MockMvc, Awaitility** (тестирование)
* **Gradle**

## Функциональность
* `POST /api/transfers` — перевод между счетами в одной транзакции:
  * валидация запроса (`@Valid`, `@NotNull`, `@Positive`, `@Digits`);
  * блокировка двух счетов через `SELECT ... FOR UPDATE` в порядке возрастания id;
  * проверки: счета существуют, счета различаются, валюты совпадают, средств достаточно;
  * обновление балансов и запись двух проводок (EXPENSE/INCOME);
  * публикация события после успешного коммита (`@TransactionalEventListener(AFTER_COMMIT)`);
* `GET /api/reports/{reportType}` — отчёты через паттерн **Strategy**: `CATEGORY_EXPENSES`, `MONTHLY_BALANCE`.
* `GET /api/reports/top-expenses` — топ-3 расходов через min-heap на `PriorityQueue`.
* **Асинхронные уведомления**: событие обрабатывается в отдельном потоке, HTTP-вызов идёт через `RestClient` с таймаутами connect 1 с / read 5 с (`notification-service.read-timeout`). Read-timeout должен быть больше `notification.delay-ms`, иначе клиент отменит запрос.
* **Отказоустойчивость**: Circuit Breaker (`notificationService`) размыкается при доле ошибок 50% в окне из 5 вызовов, fallback логирует ошибку; перевод не зависит от доступности notification-service.
* Доменные исключения и HTTP-статусы: 400 (валидация/некорректный перевод), 404 (счёт или ресурс не найден), 405 (метод не поддерживается), 409 (недостаточно средств), 500 (внутренняя ошибка без утечки деталей).

## Архитектура

`controller` -> `service` -> `repository` -> PostgreSQL. Отчёты используют `ReportStrategy` (`CategoryReportStrategy`, `MonthlyReportStrategy`). Уведомления вынесены в `NotificationClient`, вызываемый асинхронным слушателем. Схемой управляет Flyway: `V1` создаёт таблицы и индексы, `V2` добавляет CHECK-ограничения на баланс и сумму.

## Запуск
1. Создайте БД `finance_tracker` в PostgreSQL (или используйте Docker Compose, если добавите его позже).
2. Настройте подключение. По умолчанию используются `localhost:5432`, пользователь `postgres` и пароль `12345`; их можно переопределить переменными `DB_URL`, `DB_USER`, `DB_PASSWORD`.
3. Запустите сервис: `./gradlew bootRun` — он поднимется на порту 8080.
4. Для живых уведомлений запустите [notification-service](https://github.com/skvinyt/notification-service) на порту 8081. Адрес переопределяется переменной `NOTIFICATION_SERVICE_URL` (по умолчанию `http://localhost:8081`).

### Пример перевода

```bash
curl -X POST http://localhost:8080/api/transfers \
  -H "Content-Type: application/json" \
  -d '{"fromAccountId": 1, "toAccountId": 2, "amount": 1000.00}'
```

### Примеры отчётов

```bash
curl http://localhost:8080/api/reports/CATEGORY_EXPENSES
curl http://localhost:8080/api/reports/MONTHLY_BALANCE
curl http://localhost:8080/api/reports/top-expenses
```

## Тесты

```bash
./gradlew test
```

Для тестов нужен запущенный PostgreSQL с доступом по параметрам из `application.properties` (или переменных окружения). Flyway применит миграции к `finance_tracker`; тесты создают собственные данные и откатывают изменения через `@Transactional`.

Что проверяется:
* юнит-тесты `TransferService` (успех, недостаток средств, отсутствие счёта, same-account, разные валюты, некорректная сумма);
* валидация и HTTP-статусы `TransferController` через MockMvc;
* перевод через MockMvc с реальной БД и проверкой балансов/проводок;
* отчёты и стратегии, включая top-3;
* асинхронная обработка события (мок `NotificationClient`, проверка потока `Async-Notification-`);
* открытие Circuit Breaker после 5 ошибок (тест направляет клиент на заведомо недоступный `127.0.0.1:1`).

Тесты не требуют запущенного notification-service. `NotificationClientCircuitBreakerTest` намеренно использует недоступный адрес и проверяет fallback/состояние контура.

## Ограничения и следующие шаги
* Нет CRUD-эндпоинтов для пользователей/счетов/проводок — данные для демо заводятся SQL или тестами.
* Нет аутентификации/авторизации; отчёты не фильтруются по пользователю.
* Нет идемпотентности перевода и outbox для гарантированной доставки уведомлений.
* Нет Eureka, API Gateway, Docker Compose и брокера сообщений.

## Связанные репозитории
* [Notification Service](https://github.com/skvinyt/notification-service)
