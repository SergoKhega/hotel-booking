# Hotel Booking Microservices (Gateway + Booking + Hotel + Eureka)

Минимальная система из 4 сервисов на Spring Boot 3.5.x и Spring Cloud:
- API Gateway (Spring Cloud Gateway)
- Booking Service (регистрация/логин JWT, CRUD бронирований, двухшаговая согласованность)
- Hotel Management Service (CRUD отелей/номеров, рекомендации, подтверждение/компенсация)
- Eureka Server (service discovery)
- БД H2 in-memory

JWT: HS256, общий секрет через `JWT_SECRET` (по умолчанию встроен).

## Версии и требования

- Java 17+
- Maven 3.9+
- Spring Boot 3.5.x
- Spring Cloud 2025.x
- H2, Spring Data JPA, Spring Security, Resource Server, MapStruct, Lombok

## Структура модулей

- `eureka-server` — порт 8761
- `api-gateway` — порт 8080
- `hotel-service` — порт 8082
- `booking-service` — порт 8081

## Безопасность и роли

- Все сервисы — Resource Server, проверяют JWT локально по общему секрету.
- Роли: `USER`, `ADMIN`, внутренние вызовы — роль `SERVICE`.
- Gateway просто маршрутизирует, внутренние эндпойнты Hotel Service через Gateway не публикуются.

## Маршрутизация через Gateway

- `/api/booking/**`, `/api/bookings/**`, `/api/user/**` → Booking Service
- `/api/hotels`, `/api/hotels/**`, `/api/rooms`, `/api/rooms/`, `/api/rooms/recommend` → Hotel Service
- Внутренние эндпойнты Hotel Service `/api/rooms/{id}/confirm-availability` и `/api/rooms/{id}/release` через Gateway не пробрасываются (вызываются Booking Service напрямую по сервисному имени).

## Таблицы БД

Booking Service (H2):
- `users(id, username, password, role)`
- `bookings(id, user_id, room_id, start_date, end_date, status, created_at, requestId)`

Hotel Service (H2):
- `hotels(id, name, address)`
- `rooms(id, hotel_id, number, available, times_booked)`
- `room_locks(id, room_id, start_date, end_date, requestId, bookingId, status)`

Примечание: поле `available` — операционная доступность. Занятость по датам реализуется через временные блокировки (`room_locks`) на шаге согласованности.

## Сквозная корреляция и идемпотентность

- В каждом бронировании используется `requestId` (если не передан — генерируется).
- Идемпотентность сохраняется в обоих сервисах по `requestId`.
- Логика подтверждения — 2 шага:
  1) Локальная транзакция в Booking: создать `PENDING`.
  2) Удалённый вызов Hotel `/api/rooms/{id}/confirm-availability`.
     - Успех → `CONFIRMED`.
     - Ошибка/таймаут → `CANCELLED` + компенсация `POST /api/rooms/{id}/release`.

## Таймауты и повторы

- WebClient с таймаутом ~2 сек, простые повторные попытки: 3 раза с backoff 200/400/800 мс.
- Повторная доставка не создаёт дубликаты за счёт `requestId`.

## Права доступа

- USER: операции бронирования, чтение сущностей.
- ADMIN: CRUD пользователей и гостиничных сущностей.
- SERVICE: только внутренние эндпойнты подтверждения/компенсации в Hotel Service.