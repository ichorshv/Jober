# Jober – Student Job Tracker

REST API (Spring Boot + PostgreSQL), с което студенти следят кандидатурите си за работа, а компании публикуват обяви и движат кандидатите през етапите.

## Стартиране

Трябват Java 17+ и Docker.

```bash
docker compose up -d        # PostgreSQL на localhost:5433, база jobtracker
./mvnw spring-boot:run      # API на http://localhost:8080
./mvnw test                 # тестове (вдигат собствен PostgreSQL през Testcontainers)
```

При всяко стартиране `schema.sql` пресъздава таблиците и зарежда seed данните.

## Seed акаунти

Паролата на всички е `password123`.

| Роля | Email | id |
|---|---|---|
| ADMIN | `admin@jobtracker.example` | 1 |
| STUDENT | `ivan@student.example` | 2 |
| STUDENT | `maria@student.example` | 3 |
| STUDENT | `georgi@student.example` | 4 |
| STUDENT | `elena@student.example` | 5 |
| COMPANY | `hr@acme.example` | 1 |
| COMPANY | `jobs@bluebank.example` | 2 |

Студентите и компаниите са в различни таблици, затова id-тата им се повтарят. Ролята е тази, която ги различава.

## Автентикация

1. `POST /api/auth/login` с `{"email": "...", "password": "..."}` връща `{"id": 2, "role": "STUDENT", "fullNameOrName": "Ivan Petrov"}`.
2. Всяка следваща заявка изпраща двата хедъра:

```
X-User-Id: 2
X-User-Role: STUDENT
```

Без хедъри: 401. С грешна роля за действието: 403. Хедърите не се проверяват криптографски. Това е прието ограничение на проекта, не истинска защита.

```bash
curl -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ivan@student.example","password":"password123"}'

curl localhost:8080/api/students/me -H 'X-User-Id: 2' -H 'X-User-Role: STUDENT'
```

## Endpoints

Всички пътища започват с `/api`. Списъците с пагинация приемат `?page=0&size=20&sort=field,asc` и връщат `{content, page, size, totalElements, totalPages}`.

### Auth (без хедъри)
| Метод | Път | Описание |
|---|---|---|
| POST | `/auth/login` | Вход за студент, admin или компания |
| POST | `/auth/register/student` | Регистрация, винаги с роля STUDENT |
| POST | `/auth/register/company` | Регистрация на компания |

Email-ът трябва да е уникален и сред студентите, и сред компаниите (иначе 409).

### Students
| Метод | Път | Роля |
|---|---|---|
| GET | `/students/me` | STUDENT, ADMIN |
| PUT | `/students/me` | STUDENT, ADMIN |
| GET | `/students?q=` | ADMIN (търсене по име, email, университет) |
| GET | `/students/{id}` | ADMIN |
| DELETE | `/students/{id}` | ADMIN |

### Companies
| Метод | Път | Роля |
|---|---|---|
| GET | `/companies` | всички |
| GET | `/companies/{id}` | всички |
| GET | `/companies/me` | COMPANY |
| PUT | `/companies/me` | COMPANY |
| POST | `/companies` | ADMIN |
| PUT | `/companies/{id}` | ADMIN |
| DELETE | `/companies/{id}` | ADMIN |

### Job offers
| Метод | Път | Роля |
|---|---|---|
| GET | `/job-offers?type=&location=&companyId=&minSalary=&active=` | всички |
| GET | `/job-offers/{id}` | всички |
| GET | `/job-offers/popular?min=1` | всички (обяви с поне `min` кандидатури, без тези в статус SAVED) |
| GET | `/job-offers/not-applied` | STUDENT (активни обяви, по които още не е кандидатствал) |
| POST | `/job-offers` | COMPANY, ADMIN (admin подава `companyId`) |
| PUT | `/job-offers/{id}` | COMPANY (своите), ADMIN |
| PATCH | `/job-offers/{id}/close` | COMPANY (своите), ADMIN |
| DELETE | `/job-offers/{id}` | COMPANY (своите), ADMIN; 409 ако има кандидатури |

`type` е `INTERNSHIP`, `PART_TIME` или `FULL_TIME`.

### Applications
| Метод | Път | Роля |
|---|---|---|
| POST | `/applications` (body: `jobOfferId`, `notes`) | STUDENT, създава кандидатура в статус SAVED |
| GET | `/applications/me` | STUDENT |
| GET | `/applications/me/by-company` | STUDENT (брой кандидатури по компания) |
| PATCH | `/applications/{id}/apply` | STUDENT (SAVED → APPLIED) |
| PATCH | `/applications/{id}/withdraw` | STUDENT |
| GET | `/company/applications` | COMPANY (кандидатурите по своите обяви) |
| PATCH | `/applications/{id}/status` (body: `status`) | COMPANY (INTERVIEWING, OFFER или REJECTED) |
| GET | `/applications/stale` | COMPANY (своите), ADMIN (всички) |

Позволени преходи на статуса (всичко друго е 400):

| От | Към |
|---|---|
| SAVED | APPLIED, WITHDRAWN |
| APPLIED | INTERVIEWING, REJECTED, WITHDRAWN |
| INTERVIEWING | OFFER, REJECTED, WITHDRAWN |
| OFFER | WITHDRAWN |
| REJECTED, WITHDRAWN | — |

**Stale** са кандидатурите в статус APPLIED, необновявани от поне 14 дни. Освен през endpoint-а, всеки ден в 08:00 scheduled job ги записва в лога.

### Interviews
| Метод | Път | Роля |
|---|---|---|
| POST | `/interviews` (body: `applicationId`, `type`, `scheduledAt`, `locationOrLink`, `notes`) | COMPANY |
| PATCH | `/interviews/{id}/outcome` (body: `outcome`) | COMPANY |
| GET | `/interviews/application/{applicationId}` | студентът, компанията или ADMIN |

`type` е `PHONE`, `TECHNICAL`, `HR` или `ONSITE`. `outcome` е `PENDING`, `PASSED` или `FAILED`.

### Statistics
| Метод | Път | Роля |
|---|---|---|
| GET | `/stats/company-ranking` | ADMIN |

Класира компаниите по това какъв дял от кандидатурите получават отговор и колко бързо стигат до интервю.

## Грешки

Всички грешки имат еднакъв формат:

```json
{"timestamp": "...", "status": 403, "error": "Forbidden", "message": "...", "path": "/api/...", "fieldErrors": {}}
```

`fieldErrors` се връща само при 400 от валидация.

## E2E тест в Postman

`postman/Jober-e2e.postman_collection.json` минава основния сценарий: компания създава обява → студент кандидатства → компания сменя статуса и насрочва интервю → admin вижда ranking-а.

В Postman: Import → избери файла → Run collection. Приложението трябва да върви на `localhost:8080`, иначе смени променливата `baseUrl`. Collection-ът може да се пуска многократно.
