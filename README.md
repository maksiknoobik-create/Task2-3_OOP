# Карточная игра «Уно» (Java 21 + Maven + JUnit 5)

Библиотека игровой механики и консольное приложение для карточной игры «Уно» с полиморфными эффектами карт, накоплением штрафов `+2`, оспариванием карты смены цвета `+4`, воспроизводимостью по зерну (`seed`) и набором из 32 тестов JUnit 5.

---

## 1. Структура проекта (без вложенных папок, 11 основных классов)

```text
src/
├── CardColor.java            # 4 цвета (RED, YELLOW, GREEN, BLUE)
├── InvalidMoveException.java # Исключение при нарушении правил хода
├── CardEffect.java           # Интерфейс поведения карты, TableState и TurnContext
├── StandardEffects.java      # 6 классов эффектов (0..9, Пропуск, Разворот, +2, Смена цвета, +4)
├── Card.java                 # Карта: цвет + объект CardEffect
├── Deck.java                 # Колода, сброс, перетасовка и фабрика 108 карт
├── GameEvent.java            # Запечатанный интерфейс событий партии
├── Game.java                 # Игровой движок, фазы, правила и подсчёт очков
├── Bot.java                  # Стратегии RandomBot и SmartBot (через единый Random)
├── ConsoleUI.java            # Консольное форматирование событий и игровой цикл
└── Main.java                 # Интерактивное меню и режим --sim --seed=...
test/
├── UnoRulesTest.java
├── InvalidMovesAndSimulationTest.java
└── StackingAndExtensibilityTest.java
```

### Ключевые особенности архитектуры

1. **Отделение правил от вывода:** классы модели (`Game`, `Deck`, `Card`, `CardEffect`, `StandardEffects`, `GameEvent`) не обращаются к `System.out` или `Scanner`. Все методы `Game` возвращают список событий `List<GameEvent>`, а текущее состояние доступно через геттеры `Game` и `Game.Player`.
2. **Эффект карты — отдельный тип, а не `switch`:** каждый вид карты (`NumberEffect`, `SkipEffect`, `ReverseEffect`, `DrawTwoEffect`, `WildEffect`, `WildDrawFourEffect`) реализован отдельным классом `CardEffect`.
3. **Воспроизводимость:** все случайные операции (стартовая тасовка, перетасовка сброса, решения ботов) используют один и тот же `game.getRandom()` от переданного `seed`.
4. **Недопустимый ход — исключение:** при нарушении правил выбрасывается `InvalidMoveException` без повреждения состояния игры.

---

## 2. Правила и дополнения (Таск 2 + Таск 3)

- **Раздача и стартовая карта:** от 2 до 10 игроков, по 7 карт из стандартной колоды на 108 карт.
- **Допустимость хода:** совпадение по цвету, числовому номиналу или типу эффекта (либо дикая карта при отсутствии активного штрафа).
- **Добор при отсутствии хода:** команда `draw` берёт 1 карту; если она подходит, можно сразу сыграть её (`AFTER_DRAW`) или передать ход (`passTurn`).
- **Перетасовка сброса:** при пустой колоде добора все карты сброса, кроме верхней, возвращаются в колоду и перемешиваются.
- **Объявление «Уно» и штраф:** игрок с 2 картами перед своим ходом (или с 1 картой после хода) объявляет `uno`; при забытом объявлении соперники могут наложить штраф `+2` командой `catch`.
- **Накопление штрафов (`+2` поверх `+2`):** пока активен штраф `+2`, можно либо выложить своё `+2` любого цвета (`+2 -> +4 -> +6...`), либо забрать весь накопленный штраф командой `take` / `штраф`.
- **Оспаривание `+4` с проверкой руки:** следующий игрок выбирает — принять 4 карты или оспорить ход. Если у сыгравшего на руке была карта **предыдущего** активного цвета (другие дикие карты не считаются), он сам берёт 4 карты, а ход остаётся у оспорившего; иначе оспоривший берёт **6 карт** и пропускает ход.
- **Подсчёт очков:** победитель получает сумму очков всех карт на руках соперников (`0..9` по номиналу, действия — `20`, дикие карты — `50`).

---

## 3. Сборка, тесты и запуск в VS Code

В проект встроен **Maven Wrapper (`mvnw.cmd`)** и конфигурация VS Code (`.vscode/`).

- **В VS Code:** откройте папку `D:\VSCprojects\Task2-3` -> нажмите **`F5`** для запуска консольной игры или запустите тесты через вкладку **Testing**.
- **В терминале:**
```powershell
.\mvnw.cmd test
.\mvnw.cmd package
.\mvnw.cmd javadoc:javadoc
java "-Dfile.encoding=UTF-8" "-Dstdout.encoding=UTF-8" -jar target\uno-game-1.0.0.jar --sim --seed=42
```

---

## 4. Добавление новой карты с новым эффектом на защите (без правки существующих классов)

Чтобы добавить новую карту (например, **«Землетрясение»** — все соперники берут по 1 карте), достаточно создать один новый файл класса в `src/`, реализующий `CardEffect`, и добавить карту в список карт для `new Game(...)`:

```java
public final class EarthquakeEffect implements CardEffect {
    @Override
    public String getName() { return "Землетрясение"; }

    @Override
    public int getPoints() { return 30; }

    @Override
    public boolean canPlay(Card self, TableState state) {
        return state.getPendingDrawCount() == 0
                && (self.getColor() == state.getActiveColor()
                    || state.getTopCard().getEffect() instanceof EarthquakeEffect);
    }

    @Override
    public void apply(TurnContext context) {
        int current = context.getCurrentPlayerIndex();
        for (int i = 0; i < context.getPlayerCount(); i++) {
            if (i != current) {
                context.drawCardsForPlayer(i, 1);
            }
        }
        context.emitCustomEvent("Все соперники берут по 1 карте!");
    }
}
```

Ни `Game`, ни `Card`, ни `Deck`, ни `Bot`, ни `ConsoleUI` редактировать не нужно. Автоматический сценарий проверки находится в `StackingAndExtensibilityTest#customCardEffectWorksWithoutModifyingExistingClasses`.