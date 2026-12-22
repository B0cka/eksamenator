# Eksamenator
> Тренажёр ЕГЭ/ОГЭ по русскому и математике

![last commit](https://img.shields.io/github/last-commit/B0cka/eksamenator)
![license](https://img.shields.io/github/license/B0cka/eksamenator)

## Содержание
- [История](#история) · [Возможности](#возможности) · [Запуск](#запуск)
- [Как это работает](#как-это-работает) · [Структура](#структура-проекта)
- [Данные](#данные) · [Тесты](#тесты) · [Roadmap](#roadmap) · [Лицензия](#лицензия)

## История

Этот проект создавался как решение, в противовес аналогам по типу "Решу егэ". У проекта есть собственная философия: не мешать юзеру решать задания, чтобы ничего его не отвлекало от этого.
Проект с этим справился ...


## Возможности
Вход через OAuth VK ID, через почту, режим потока, решение различных заданий и предметов, проверка тестовой части, поток для отработки ошибок, Payment блок.

## Запуск

git clone https://github.com/B0cka/eksamenator.git && cd eksamenator
cp .env.example .env   <!-- заполнить -->
docker compose up -d --build

## Как это работает

*VK OAuth (PKCE)*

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
*Получение пачки заданий*

```mariadb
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

*Refresh (ротация):*

```mariadb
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

## Структура проекта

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


## Данные


## Статус модулей

## Тесты
mvn test

## Roadmap


## Лицензия
MIT — см. [LICENSE](LICENSE).
Автор: B0cka · timurbockarev069@gmail.com · @B0cka