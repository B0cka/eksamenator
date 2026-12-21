# Eksamenator
> Тренажёр ЕГЭ/ОГЭ по русскому: банк заданий ФИПИ и РЕШУ, персональный поток
> задач и аналитика слабых тем. Полгода в проде, пик — 3 000+ решений в день.

![stars](https://img.shields.io/github/stars/B0cka/eksamenator)
![last commit](https://img.shields.io/github/last-commit/B0cka/eksamenator)
![license](https://img.shields.io/github/license/B0cka/eksamenator)

![demo](docs/demo.gif)

## Цифры из прода
| Метрика | Значение |
|---|---|
| Пик решений/день | … |
| Учеников за месяц | … |
| Заданий в банке | … |
| Тестов | … |

## Содержание
- [История](#история) · [Возможности](#возможности) · [Запуск](#запуск)
- [Как это работает](#как-это-работает) · [Структура](#структура-проекта)
- [Данные](#данные) · [Тесты](#тесты) · [Roadmap](#roadmap) · [Лицензия](#лицензия)

## История


## Возможности


## Запуск

git clone https://github.com/B0cka/eksamenator.git && cd eksamenator
cp .env.example .env   <!-- заполнить -->
docker compose up -d --build


## Как это работает


## Структура проекта
     НЕ дерево файлов — статья разрешает диаграммы, жюри любит схемы -->

## Данные
     как получено: парсер локально → solver → импорт JSON в прод -->

## Инженерные истории

## Статус модулей
     hint-generator — экспериментальный, AI-assisted, в проде не запускался -->

## Тесты
mvn test   <!-- Testcontainers: нужен docker; перечисли жемчужины: конкурентность, регрессии ФИПИ -->

## Roadmap

## Лицензия
MIT — см. [LICENSE](LICENSE).
Автор: B0cka · timurbockarev069@gmail.com · @B0cka