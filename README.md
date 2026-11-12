# Карточная игра «Уно» (Java 21 + Maven + JUnit 5)

Библиотека игровой механики и консольное приложение для карточной игры «Уно» с полиморфными эффектами карт, встроенными ботами и воспроизводимой симуляцией по зерну случайности (`seed`).

## Структура проекта (без вложенных папок)

```text
src/
├── CardColor.java            # Игровые цвета
├── InvalidMoveException.java # Исключение при нарушении правил хода
├── CardEffect.java           # Интерфейс поведения карты (без switch по номеру)
├── StandardEffects.java      # Обычные числа (0..9), Пропуск, Разворот, +2, Смена цвета, +4
├── Card.java                 # Карта (цвет + эффект CardEffect)
├── Deck.java                 # Колода, сброс, перетасовка и стандартный набор 108 карт
├── GameEvent.java            # Журнальные события игры
├── Game.java                 # Игровой движок и правила партии
├── Bot.java                  # Встроенные стратегии RandomBot и SmartBot
├── ConsoleUI.java            # Форматирование событий и цикл консольного ввода-вывода
└── Main.java                 # Консольное меню и режим симуляции (--sim --seed=42)
test/
├── UnoRulesTest.java
└── InvalidMovesAndSimulationTest.java
```

## Запуск и тесты

В VS Code: откройте папку проекта, нажмите `F5` для запуска или используйте вкладку **Testing** для JUnit 5.

В терминале:
```powershell
.\mvnw.cmd test
.\mvnw.cmd package
java "-Dfile.encoding=UTF-8" "-Dstdout.encoding=UTF-8" -jar target\uno-game-1.0.0.jar --sim --seed=42
```