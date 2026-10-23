/**
 * Игровые цвета карт и активный цвет на столе.
 */
public enum CardColor {
    RED("Красный", "К"),
    YELLOW("Жёлтый", "Ж"),
    GREEN("Зелёный", "З"),
    BLUE("Синий", "С");

    private final String displayName;
    private final String shortCode;

    CardColor(String displayName, String shortCode) {
        this.displayName = displayName;
        this.shortCode = shortCode;
    }

    /**
     * Возвращает русское название цвета.
     *
     * @return название цвета
     */
    public String getDisplayName() {
        return displayName;
    }

    /**
     * Возвращает однобуквенное обозначение цвета.
     *
     * @return короткий код цвета
     */
    public String getShortCode() {
        return shortCode;
    }
}
