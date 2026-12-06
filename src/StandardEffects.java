/**
 * Набор стандартных полиморфных эффектов карт «Уно».
 * Каждый эффект представлен отдельным классом без использования {@code switch} по номеру карты.
 */
public final class StandardEffects {

    private static final int ACTION_CARD_POINTS = 20;
    private static final int WILD_CARD_POINTS = 50;

    private StandardEffects() {
    }

    private static boolean matchesColorOrSameEffect(
            Card self,
            CardEffect.TableState state,
            Class<? extends CardEffect> effectClass) {
        if (state.getPendingDrawCount() > 0) {
            return false;
        }
        return (self.getColor() != null && self.getColor() == state.getActiveColor())
                || effectClass.isInstance(state.getTopCard().getEffect());
    }

    /**
     * Эффект обычной числовой карты (номиналом от 0 до 9).
     */
    public static final class NumberEffect implements CardEffect {

        private final int value;

        /**
         * Создаёт числовой эффект.
         *
         * @param value номинал карты (0..9)
         */
        public NumberEffect(int value) {
            if (value < 0 || value > 9) {
                throw new IllegalArgumentException("Номинал карты должен быть от 0 до 9: " + value);
            }
            this.value = value;
        }

        /**
         * Возвращает числовой номинал карты.
         *
         * @return номинал от 0 до 9
         */
        public int getValue() {
            return value;
        }

        @Override
        public String getName() {
            return String.valueOf(value);
        }

        @Override
        public int getPoints() {
            return value;
        }

        @Override
        public boolean canPlay(Card self, TableState state) {
            if (state.getPendingDrawCount() > 0) {
                return false;
            }
            if (self.getColor() != null && self.getColor() == state.getActiveColor()) {
                return true;
            }
            return state.getTopCard().getEffect() instanceof NumberEffect other
                    && other.value == this.value;
        }

        @Override
        public void apply(TurnContext context) {
            // Обычная числовая карта не меняет порядок хода.
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof NumberEffect other && this.value == other.value;
        }

        @Override
        public int hashCode() {
            return Integer.hashCode(value);
        }
    }

    /**
     * Эффект карты «Пропуск хода».
     */
    public static final class SkipEffect implements CardEffect {

        @Override
        public String getName() {
            return "Пропуск";
        }

        @Override
        public int getPoints() {
            return ACTION_CARD_POINTS;
        }

        @Override
        public boolean canPlay(Card self, TableState state) {
            return matchesColorOrSameEffect(self, state, SkipEffect.class);
        }

        @Override
        public void apply(TurnContext context) {
            context.skipNextPlayer();
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof SkipEffect;
        }

        @Override
        public int hashCode() {
            return SkipEffect.class.hashCode();
        }
    }

    /**
     * Эффект карты «Разворот направления».
     */
    public static final class ReverseEffect implements CardEffect {

        @Override
        public String getName() {
            return "Разворот";
        }

        @Override
        public int getPoints() {
            return ACTION_CARD_POINTS;
        }

        @Override
        public boolean canPlay(Card self, TableState state) {
            return matchesColorOrSameEffect(self, state, ReverseEffect.class);
        }

        @Override
        public void apply(TurnContext context) {
            context.reverseDirection();
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof ReverseEffect;
        }

        @Override
        public int hashCode() {
            return ReverseEffect.class.hashCode();
        }
    }

    /**
     * Эффект карты «Возьми две» (+2).
     */
    public static final class DrawTwoEffect implements CardEffect {

        @Override
        public String getName() {
            return "+2";
        }

        @Override
        public int getPoints() {
            return ACTION_CARD_POINTS;
        }

        @Override
        public boolean canPlay(Card self, TableState state) {
            boolean topIsDrawTwo = state.getTopCard().getEffect() instanceof DrawTwoEffect;
            if (state.getPendingDrawCount() > 0) {
                return topIsDrawTwo;
            }
            return (self.getColor() != null && self.getColor() == state.getActiveColor())
                    || topIsDrawTwo;
        }

        @Override
        public void apply(TurnContext context) {
            context.addPendingDraw(2);
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof DrawTwoEffect;
        }

        @Override
        public int hashCode() {
            return DrawTwoEffect.class.hashCode();
        }
    }

    /**
     * Эффект дикой карты «Смена цвета».
     */
    public static final class WildEffect implements CardEffect {

        @Override
        public String getName() {
            return "Смена цвета";
        }

        @Override
        public int getPoints() {
            return WILD_CARD_POINTS;
        }

        @Override
        public boolean requiresColorChoice() {
            return true;
        }

        @Override
        public boolean canPlay(Card self, TableState state) {
            return state.getPendingDrawCount() == 0;
        }

        @Override
        public void apply(TurnContext context) {
            context.setActiveColor(context.getChosenColor());
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof WildEffect;
        }

        @Override
        public int hashCode() {
            return WildEffect.class.hashCode();
        }
    }

    /**
     * Эффект дикой карты «Возьми четыре» (+4) с выбором цвета и оспариванием.
     */
    public static final class WildDrawFourEffect implements CardEffect {

        @Override
        public String getName() {
            return "+4";
        }

        @Override
        public int getPoints() {
            return WILD_CARD_POINTS;
        }

        @Override
        public boolean requiresColorChoice() {
            return true;
        }

        @Override
        public boolean canPlay(Card self, TableState state) {
            return state.getPendingDrawCount() == 0;
        }

        @Override
        public void apply(TurnContext context) {
            CardColor previousColor = context.getPreviousActiveColor();
            context.setActiveColor(context.getChosenColor());
            context.initiateDrawChallenge(4, 6, previousColor);
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof WildDrawFourEffect;
        }

        @Override
        public int hashCode() {
            return WildDrawFourEffect.class.hashCode();
        }
    }
}
