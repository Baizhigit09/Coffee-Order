# ☕ Coffee-Service

Бэкенд кофейни на микросервисах: Java + Spring Boot. Пользователь регистрируется, смотрит меню, оформляет заказ, а администратор ведёт заказ по статусам от «создан» до «выдан». Все запросы проходят через API Gateway, который проверяет JWT.

Учебный проект для портфолио. Монорепозиторий: каждый сервис лежит в своей папке и собирается отдельным Gradle-проектом.

## Архитектура

```
                    ┌──────────────────────┐
  Клиент ─────────► │  API Gateway :8080   │  проверка JWT,
  (Postman, фронт)  │  Spring Cloud Gateway│  заголовки X-User-Id / X-User-Role
                    └─────┬───────┬────────┘
              /auth, /users│       │/menu         │/orders
                    ┌──────▼──┐ ┌──▼────────┐ ┌───▼───────────┐
                    │  User   │ │   Menu    │◄┤ Service-Order │  RestClient:
                    │  :8081  │ │   :8082   │ │    :8083      │  цена и наличие напитка
                    └────┬────┘ └─────┬─────┘ └──────┬────────┘
                    cs-users-db  menu-service-db  order-service-db
                              (PostgreSQL :5433)
```

Принципы:

- **Database per service.** У каждого сервиса своя база. Связей (FK) между базами нет: `orders.user_id` и `order_items.drink_id` хранятся просто как числа.
- **JWT проверяется один раз, в Gateway.** Gateway достаёт из токена `userId` и `role` и передаёт их дальше в заголовках `X-User-Id` и `X-User-Role`. Такие же заголовки, пришедшие от клиента, Gateway всегда удаляет, поэтому подделать их нельзя.
- **Menu и Order доверяют этим заголовкам** (`HeaderAuthFilter`). Значит, их порты нельзя открывать наружу: снаружи доступен только Gateway.
- **Снимок цены.** В заказе сохраняются название и цена напитка на момент покупки. Если в меню цена изменится, старые заказы останутся прежними.

## Сервисы

| Сервис | Порт | База | За что отвечает |
|---|---|---|---|
| `Api-Gateway` | 8080 | — | Единая точка входа, маршрутизация, проверка JWT |
| `User-Service` | 8081 | `cs-users-db` | Регистрация, вход, выдача JWT, профиль |
| `Menu-Service` | 8082 | `menu-service-db` | Категории и напитки, CRUD, пагинация, фильтр по категории |
| `Service-Order` | 8083 | `order-service-db` | Заказы, подсчёт суммы, статусы, вызов Menu-Service |

## Стек

| Что | Чем |
|---|---|
| Язык | Java 21 (User-Service на Java 25) |
| Фреймворк | Spring Boot 4.1 / 4.2: Web MVC, Data JPA, Validation, Security, Actuator |
| Gateway | Spring Cloud Gateway Server WebFlux (Spring Cloud 2026.0.0) |
| Аутентификация | JWT (JJWT 0.12.6, HS256), пароли в BCrypt |
| База данных | PostgreSQL, миграции Flyway, `ddl-auto=validate` |
| Межсервисные вызовы | `RestClient` с таймаутами (connect 2 c, read 3 c) |
| Документация API | springdoc-openapi (Swagger UI в Menu-Service) |
| Прочее | Lombok, Gradle, Postman |

## API

Все запросы идут через Gateway: `http://localhost:8080`.

### Аутентификация (User-Service)

| Метод | Путь | Доступ | Описание |
|---|---|---|---|
| POST | `/auth/register` | все | Регистрация → 201 |
| POST | `/auth/login` | все | Вход → `{ token, user }` |
| GET | `/users/me` | USER, ADMIN | Профиль текущего пользователя |

В токене: `sub` = id пользователя, `role` = `USER` или `ADMIN`. Срок жизни 1 час.

### Меню (Menu-Service)

| Метод | Путь | Доступ | Описание |
|---|---|---|---|
| GET | `/menu?categoryId=&page=&size=` | все | Список напитков, по 10 на страницу |
| GET | `/menu/{id}` | все | Один напиток |
| POST | `/menu` | ADMIN | Добавить напиток → 201 |
| PUT | `/menu/{id}` | ADMIN | Изменить напиток (цена, `available` и т.д.) |
| DELETE | `/menu/{id}` | ADMIN | Удалить → 204 |

При первом запуске миграция `V2__seed_menu.sql` добавляет категории «Кофе», «Чай», «Десерты» и 6 напитков (Эспрессо, Капучино, Латте, два чая, Чизкейк).

### Заказы (Service-Order)

| Метод | Путь | Доступ | Описание |
|---|---|---|---|
| POST | `/orders` | USER, ADMIN | Создать заказ → 201 |
| GET | `/orders/my?page=&size=` | USER, ADMIN | Мои заказы, новые сверху |
| GET | `/orders/{id}` | владелец или ADMIN | Заказ по id (чужой заказ → 404) |
| PATCH | `/orders/{id}/status` | ADMIN | Сменить статус |

Пример тела `POST /orders`:

```json
{ "items": [ { "drinkId": 1, "quantity": 2 }, { "drinkId": 3, "quantity": 1 } ] }
```

Одинаковые `drinkId` склеиваются в одну позицию. `quantity` от 1 до 20.

### Статусы заказа

```
CREATED ──► PAID ──► PREPARING ──► READY ──► DONE
   │          │
   └──────────┴──► CANCELED
```

Любой другой переход (назад, или отмена готового заказа) → 409.

### Коды ошибок

| Код | Когда |
|---|---|
| 400 | Не прошла валидация тела запроса |
| 401 | Нет токена, токен испорчен или просрочен |
| 403 | Не хватает роли (например, USER меняет статус) |
| 404 | Заказ или напиток не найден, чужой заказ |
| 409 | Email уже занят; напиток недоступен; недопустимый переход статуса |
| 422 | В заказе напиток, которого нет в меню |
| 503 | Menu-Service не отвечает при создании заказа |

## Запуск локально

### 1. PostgreSQL

Нужен PostgreSQL на порту **5433** и три базы:

```sql
CREATE DATABASE "cs-users-db";
CREATE DATABASE "menu-service-db";
CREATE DATABASE "order-service-db";
```

Таблицы создаёт Flyway при старте сервиса, вручную ничего делать не нужно.

### 2. Переменные окружения

| Переменная | Где | Значение |
|---|---|---|
| `JWT_SECRET` | User-Service, Api-Gateway | Один и тот же секрет, минимум 32 символа |
| `SPRING_DATASOURCE_PASSWORD` | Menu-Service, Service-Order | Пароль от PostgreSQL |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` | Menu, Order | Если отличаются от значений по умолчанию |
| `USER_SERVICE_URL`, `MENU_SERVICE_URL`, `ORDER_SERVICE_URL` | Gateway, Order | Адреса сервисов (по умолчанию `localhost`) |

В IntelliJ IDEA их задают в Run Configuration → Environment variables. Пароли и секреты в репозиторий не коммитятся.

### 3. Порядок запуска

```bash
cd User-Service   && ./gradlew bootRun   # 8081
cd Menu-Service   && ./gradlew bootRun   # 8082
cd Service-Order  && ./gradlew bootRun   # 8083
cd Api-Gateway    && ./gradlew bootRun   # 8080
```

Проверка: `GET http://localhost:8082/actuator/health` и `GET http://localhost:8083/actuator/health` → `UP`.
Swagger UI меню: `http://localhost:8082/swagger-ui/index.html`.

### 4. Быстрая проверка

```bash
# регистрация и вход
curl -X POST localhost:8080/auth/register -H "Content-Type: application/json" \
  -d '{"fullName":"Test User","email":"test@mail.kz","password":"password123"}'

TOKEN=$(curl -s -X POST localhost:8080/auth/login -H "Content-Type: application/json" \
  -d '{"email":"test@mail.kz","password":"password123"}' | sed 's/.*"token":"\([^"]*\)".*/\1/')

# меню без токена
curl localhost:8080/menu

# заказ
curl -X POST localhost:8080/orders -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" -d '{"items":[{"drinkId":1,"quantity":3}]}'
```

Ожидается заказ на 2400.00 (3 × Эспрессо по 800).

Чтобы сделать пользователя администратором:

```sql
UPDATE users SET role = 'ADMIN' WHERE id = 1;  -- в базе cs-users-db
```

Потом нужно заново выполнить `POST /auth/login`: роль записывается в токен при входе.

### Postman

В папке `Claude outputs/` лежит коллекция `Coffee-Order-tests.postman_collection.json`: 30+ запросов на создание заказов, валидацию, доступ к чужим заказам, все переходы статусов, недоступный напиток, остановленный Menu (503) и health-проверки.

## Структура проекта

```
Coffee-Service/
├── Api-Gateway/        JwtAuthFilter (GlobalFilter), маршруты в application.properties
├── User-Service/       controllers, services, security (JwtService, JwtAuthFilter), Flyway V1
├── Menu-Service/       controllers, service, mappers, security (HeaderAuthFilter), Flyway V1–V2
├── Service-Order/      controllers, service, client (MenuClient), security, Flyway V1
└── Claude outputs/     Postman-коллекция
```

Внутри каждого сервиса одни и те же слои: `controllers → service → repositories`, DTO отдельно от сущностей, мапперы, `GlobalExceptionHandler` для ошибок.

## Что сделано

- [x] User-Service: регистрация, вход, JWT, BCrypt, `/users/me`
- [x] Menu-Service: CRUD напитков, категории, пагинация, фильтр, тестовые данные, роли
- [x] Service-Order: заказы, вызов Menu через RestClient, снимок цены, статусы, 503 при недоступном Menu
- [x] API Gateway: маршрутизация, проверка JWT, защита от подмены заголовков `X-User-*`
- [x] Ручная проверка всех сценариев в Postman

## Что дальше

- [ ] Unit-тесты `OrderServiceImpl` (JUnit 5 + Mockito, `MenuClient` как mock), интеграционные тесты на Testcontainers
- [ ] Dockerfile для каждого сервиса и общий `docker-compose.yml` (наружу открыт только Gateway)
- [ ] Kafka: событие `order.created`, новый Payment-Service, смена статуса на `PAID` по событию
- [ ] Resilience4j вокруг `MenuClient`: retry и circuit breaker
- [ ] Swagger во всех сервисах, единый формат ошибок (ProblemDetail)

## Известные недочёты

- User-Service берёт адрес и пароль базы прямо из `application.properties`, а не из переменных окружения, как Menu и Order. Это нужно поправить до Docker.
- Версии разъехались: User-Service на Java 25 и Boot 4.1, Order и Gateway на Boot 4.2. Стоит привести всё к одной версии.
- В корне репозитория остался пустой шаблон `Coffee-Service` (`build.gradle`, `src/`) от Spring Initializr, его можно удалить.
- JVM сервисов работает в поясе +06:00, а Казахстан теперь живёт по +05:00, поэтому `createdAt` сдвинут на час. Нужно задать часовой пояс в настройках.
- В User-Service включено `spring.main.allow-circular-references=true`. Лучше убрать циклическую зависимость бинов и выключить этот флаг.
