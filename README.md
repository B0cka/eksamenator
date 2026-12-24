<div align="center">

# Eksamenator

**Тренажёр ЕГЭ/ОГЭ по русскому и математике**

[![last commit](https://img.shields.io/github/last-commit/B0cka/eksamenator?style=for-the-badge&color=2ea44f)](https://github.com/B0cka/eksamenator/commits)
[![license](https://img.shields.io/github/license/B0cka/eksamenator?style=for-the-badge&color=blue)](LICENSE)
![Java](https://img.shields.io/badge/Java_21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring](https://img.shields.io/badge/Spring_Boot_3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Postgres](https://img.shields.io/badge/PostgreSQL_16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-DC382D?style=for-the-badge&logo=redis&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)

[История](#история) · [Возможности](#возможности) · [Запуск](#запуск) · [Как это работает](#как-это-работает) · [Структура](#структура-проекта)<br>
[Данные](#данные) · [Тесты](#тесты) · [Roadmap](#roadmap) · [Лицензия](#лицензия)


</div>

---

<a id="история"></a>
## История

Eksamenator появился как противовес аналогам вроде «Решу ЕГЭ»: слишком много всего мешает просто решать задания. Отсюда философия проекта — **не мешать ученику**: ничего лишнего между ним и задачей.

---

<a id="возможности"></a>
## Возможности

-  **Гостевой режим без регистрации** — решение, чтобы не заставлять регистироваться, прогресс сохраняется автоматически. → [AuthServiceImpl](gia-core/src/main/java/com/B0cka/ege/service/impl/AuthServiceImpl.java)
-  **VK ID (PKCE) + вход через почту** с подтверждением. → [VkOAuthServiceImpl](gia-core/src/main/java/com/B0cka/ege/service/impl/VkOAuthServiceImpl.java) · [SMTP_Service](SMTP_Service/)
- **Ротация refresh-токенов** — короткий access, долгий refresh в httpOnly-cookie. → [RefreshTokenService](gia-core/src/main/java/com/B0cka/ege/component/security/RefreshTokenService.java)
- **Банк заданий ФИПИ** — русский и математика, ЕГЭ и ОГЭ, фильтр по источнику. → [TaskController](gia-core/src/main/java/com/B0cka/ege/controller/TaskController.java) · [parser-service](parser-service/)
- **Flow — поток, который решает, что лучше решать сейчас** — сам выбирает тип задания (слабые темы / новые / повторение) и объясняет почему. → [FlowPolicy](gia-core/src/main/java/com/B0cka/ege/service/flow/FlowPolicy.java)
- **Генератор вариантов + серверная проверка** с нормализацией ответов («0,9» = «0.9» для математики). → [VariantController](gia-core/src/main/java/com/B0cka/ege/controller/VariantController.java) · [AnswerMatcher](common/src/main/java/com/B0cka/common/answer/AnswerMatcher.java)
- **Аналитика прогресса** — слабые места, кривая забывания, огонек и освоенные типы, карта нарешашанных заданий. → [AnalyticsController](gia-core/src/main/java/com/B0cka/ege/controller/AnalyticsController.java)
- **Формулы и чертежи не теряются** — MathML + зеркалирование картинок в своё S3. → [FipiMathParserServiceImpl](parser-service/src/main/java/com/B0cka/serviceInterfase/impl/FipiMathParserServiceImpl.java) · [ImageImportServiceImpl](gia-core/src/main/java/com/B0cka/ege/service/impl/ImageImportServiceImpl.java)
---

<a id="запуск"></a>
## Запуск

```bash
git clone https://github.com/B0cka/eksamenator.git && cd eksamenator
cp .env.example .env
docker compose up -d --build
```

---

<a id="как-это-работает"></a>
## Как это работает

<details>
<summary><i>VK OAuth (PKCE)</i></summary>

```mermaid
%%{init: {'themeVariables': {'fontSize': '12px'}, 'sequence': {'actorMargin': 30, 'messageMargin': 25, 'boxMargin': 5, 'width': 120}}}%%
sequenceDiagram
autonumber
participant U as Браузер
participant B as gia-core
participant R as Redis
participant VK as VK ID
participant P as Postgres

    U->>B: GET /api/auth/vk/login
    B->>B: state = UUID, verifier = random(64)<br/>challenge = base64url(SHA256(verifier))
    B->>R: vk_auth:{state} = verifier (TTL 10 мин)
    B-->>U: 302 → id.vk.ru/authorize (S256, scope)
    U->>VK: логин + согласие
    VK-->>U: 302 → /api/auth/vk/callback?code&state&device_id
    U->>B: GET /callback
    B->>R: GET vk_auth:{state}
    alt state не найден / истёк
        B-->>U: 302 → фронт ?reason=csrf
    else state валиден
        B->>R: DEL vk_auth:{state} (одноразовый)
        B->>VK: POST /oauth2/auth (code + verifier + service_token)
        VK-->>B: access_token
        B->>VK: POST /oauth2/user_info
        VK-->>B: vk_id, email, имя
        B->>P: найти по oauth_id или создать (USER + CONUSER)
        B->>R: refresh:{token} = userId (TTL 60 дней)
        B-->>U: 302 → фронт + Set-Cookie refreshToken<br/>(httpOnly, Secure, SameSite=None)
    end
```

</details>

<details>
<summary><i>Получение пачки заданий</i></summary>

```mermaid
%%{init: {'themeVariables': {'fontSize': '12px'}, 'sequence': {'actorMargin': 30, 'messageMargin': 25, 'boxMargin': 5, 'width': 120}}}%%
sequenceDiagram
    autonumber
    participant F as Фронтенд
    participant B as gia-core
    participant R as Redis
    participant P as Postgres

    F->>B: GET /ege/tasks/{type}/{count}/{subject} (Bearer JWT)
    B->>B: JWT-фильтр + @PreAuthorize(USER/CONUSER/GOD_MODE)
    B->>R: SMEMBERS ege:tasks:grade:…:type:… (TTL 2 ч)
    alt кэш id пуст
        B->>P: SELECT id по grade/type/subject
        B->>R: восстановить кэш
    end
    B->>P: findAllById + картинки (EntityGraph)
    B->>B: фильтр по source (мало задач → все источники)
    B->>R: SMEMBERS ege:user:{id}:…:solved (TTL 12 дней)
    alt кэш прогресса пуст
        B->>P: выданные BANK-задания юзера
    end
    B->>B: минус уже выданные → shuffle → take(count)
    alt всё выдано, круг закончен
        B->>P: DELETE выданные BANK-строки
        B->>R: DEL ключ прогресса → начинаем заново
    end
    B->>R: SADD выбранные в прогресс
    B-->>F: 200 [TaskDto] (картинки → S3 URL)
    B--)P: @Async: solved_tasks (myself=false, mode=BANK)
    B--)P: @TrackEvent: app_events (TASK_BATCH_REQUEST)
```

</details>

<details>
<summary><i>Refresh (ротация)</i></summary>

```mermaid
%%{init: {'themeVariables': {'fontSize': '12px'}, 'sequence': {'actorMargin': 30, 'messageMargin': 25, 'boxMargin': 5, 'width': 120}}}%%
sequenceDiagram
    autonumber
    participant F as Фронтенд
    participant B as gia-core
    participant R as Redis
    participant P as Postgres

    F->>B: POST /api/auth/refresh (Cookie: refreshToken)
    B->>R: GET refresh:{token}
    alt не найден / истёк
        B-->>F: 401 → нужен новый логин
    else валиден
        B->>P: юзер по externalId
        B->>R: DEL старый refresh (ротация!)
        B->>R: SET новый refresh (TTL 60 дней)
        B->>R: GET payment:role:{id}
        alt кэш роли пуст
            B->>P: entitlements: expires_at > now?
            B->>R: роль или NONE-маркер (TTL 2 ч)
        end
        B->>B: JWT = HS256(userId, roles + Pro?) (TTL 15 мин)
        B-->>F: 200 {accessToken, roles} + Set-Cookie новый refresh
    end
```

</details>

---

<a id="структура-проекта"></a>
## Структура проекта

```text
eksamenator/
├── common/
├── data/
├── fipi-images/
├── fipi_export/
├── gia-core/
├── hint-generator/
├── parser-service/
├── SMTP_Service/
└── solver/
```

---

<a id="данные"></a>
## Данные
-- Пополнение банка через банк фипи, а также добавление авторских заданий
---

<a id="статус-модулей"></a>
## Статус модулей

 Модуль                    | Роль                     |     Статус      |
|--------------------------|--------------------------|:---------------:|
| `gia-core`               | ядро продукта            |      прод       |
| `SMTP_Service`           | почта                    |      прод       |
| `parser-service`         | наполнение банка         |    локально     |
| `solver`                 | решение + транскрибация  |    локально     |
| `hint-generator`         | AI-подсказки             |   эксперимент   |
| `payment`                | внешний платёжный модуль | отключён в демо |
| postgres / redis / silo  | инфраструктура           |      прод       |

---
<a id="тесты"></a>
## Тесты

```bash
mvn test 
```

~300 тестов: 28 классов в `gia-core` + `AnswerMatcherTest` в `common` + ~10 в `hint-generator`. Пирамида: юнит (Mockito) → HTTP-контракты (MockMvc) → полная интеграция (Testcontainers: Postgres+Redis, Liquibase). Внешние HTTP мокятся локально (WireMock / MockRestServiceServer)

### Опись по направлениям

| Направление | Классы | Что проверяют |
|---|---|---|
| **Банк заданий** | `TaskServiceImplTest`, `TasksFullAppTest`, `TaskImportServiceImplTest`, `QuestionsNormalizerTest` | выдача пачки без повторов, cache-miss→DB, сброс круга когда всё выдано, fallback по источнику; EGE/OGE endpoints, 401/404; импорт реального датасета ФИПИ (MathML, подмена картинок на S3); нормализация нумерованных строк на реальных заданиях (4C639E, 309691, 231649) |
| **Flow** | `FlowPolicyTest`, `FlowTaskServiceTest`, `FlowApiContractTest`, `FlowPaymentJourneyIntegrationTest`, `FlowPerformanceProbe` | классификация WEAK/EXPLORE/REVIEW/NORMAL по точным границам, детерминизм и ротация; дневной лимит и границы продуктового дня, fallback между типами, строгий source без траты квоты; контракты и роли; сквозной путь «лимит→чекаут→колбэк→разблокировка тем же JWT»; перф p50/p95 (opt-in) |
| **Варианты** | `VariantServiceImplTest`, `VariantFullAppTest` | генерация с дедупликацией, серверная проверка с нормализацией (« 4 2 »=«42», регистр), история и фильтры; полный цикл generate→submit→result→history, 401 на всех эндпоинтах |
| **Аналитика** | `AnalyticsServiceImplTest`, `AnalyticsRepositoryTest`, `AnalyticsFullAppTest` | кривая забывания 0.95^(days/7), слабость с порогом ≥5 попыток, mastering; нативные SQL-проекции на живой БД; изоляция по юзеру/grade; endpoints + 401 |
| **Авторизация** | `AuthServiceImplTests` | гость, вход по почте/username, неверный пароль, disabled, OAuth-provider mismatch, refresh+ротация+payment-роль, подтверждение почты |
| **Платежи / entitlements** | `CheckoutAttemptsTest`, `PaymentServiceImplTest`, `PaymentCallbackProcessorTest`, `EntitlementServiceImplTest`, `EntitlementCacheTest`, `EntitlementCacheIntegrationTest`, `PaymentServiceClientTest`, `PaymentCheckoutIntegrationTest`, `PaymentCallbackIntegrationTest` | идемпотентность чекаутов и колбэков, коллизия event_id, продление от expires_at, NONE-маркер и TTL кэша; HMAC колбэка (valid/invalid/stale), параллельные колбэки, чужой платёж 404; WireMock-коды 200/201/409/503, запрет редиректов |
| **Подсказки / квоты** | `TaskHintServiceTest`, `TaskHintLimitsTest`, `HintQuotaDatabaseTest`, `TaskHintReadRepositoryTest` | paywall по уровням, god-mode бесплатно, списание один раз, откат при лимите; 20 потоков в лимит 8 → ровно 8 CHARGED; хэш-матчинг подсказок и «отвеченность» на живой БД |
| **Нормализация ответов** | `AnswerMatcherTest` (common) | математика: «0,9»=«0.9», nbsp/тонкий пробел/минус; остальные предметы строго; пустые/null |
| **hint-generator** (эксперимент) | ~10 юнит-тестов | анти-спойлер/формат-гарды, парсер вывода модели, пайплайн, промпты, HTTP-клиент |

<a id="roadmap"></a>
## Roadmap
### Ближайшее
- [ ] Словарные слова
- [ ] Разбор ошибок по строкам

### Дальше
- [ ] Новые предметы(информатика к примеру)
- [ ] Дашборд метрик
---

<a id="лицензия"></a>
## Лицензия

<div align="center">

MIT — см. [LICENSE](LICENSE).
Автор: B0cka · timurbockarev069@gmail.com · @B0cka

</div>