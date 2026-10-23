import java.util.Objects;

/**
 * Игровая карта, объединяющая цвет (для цветных карт) и объект поведения {@link CardEffect}.
 */
public final class Card {

    private final CardColor color;
    private final CardEffect effect;

    /**
     * Создаёт игровую карту.
     *
     * @param color  цвет карты или {@code null} для бесцветной дикой карты
     * @param effect объект поведения карты
     */
    public Card(CardColor color, CardEffect effect) {
        this.color = color;
        this.effect = Objects.requireNonNull(effect, "Эффект карты не может быть null");
    }

    /**
     * Возвращает цвет карты или {@code null} для дикой карты.
     *
     * @return цвет карты или {@code null}
     */
    public CardColor getColor() {
        return color;
    }

    /**
     * Возвращает объект поведения карты.
     *
     * @return эффект карты
     */
    public CardEffect getEffect() {
        return effect;
    }

    /**
     * Возвращает стоимость карты в очках.
     *
     * @return очки за карту
     */
    public int getPoints() {
        return effect.getPoints();
    }

    /**
     * Показывает, нужно ли выбирать активный цвет при ходе этой картой.
     *
     * @return {@code true}, если требуется выбор цвета
     */
    public boolean requiresColorChoice() {
        return effect.requiresColorChoice();
    }

    /**
     * Проверяет, допустим ли ход этой картой при текущем состоянии стола.
     *
     * @param state состояние стола
     * @return {@code true}, если карту можно выложить
     */
    public boolean canPlayOn(CardEffect.TableState state) {
        Objects.requireNonNull(state, "Состояние стола не может быть null");
        return effect.canPlay(this, state);
    }

    @Override
    public String toString() {
        if (color == null) {
            return "[" + effect.getName() + "]";
        }
        return "[" + color.getDisplayName() + " " + effect.getName() + "]";
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        return obj instanceof Card other
                && color == other.color
                && Objects.equals(effect, other.effect);
    }

    @Override
    public int hashCode() {
        return Objects.hash(color, effect);
    }
}
