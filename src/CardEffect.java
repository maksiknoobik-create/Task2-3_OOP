/**
 * Поведение карты как отдельный полиморфный тип вместо {@code switch} по номеру или названию.
 * <p>
 * Новая карта с новым эффектом добавляется путём создания новой реализации этого интерфейса
 * без изменения уже написанных классов игры.
 */
public interface CardEffect {

    /**
     * Доступное только для чтения состояние стола для проверки допустимости хода.
     */
    interface TableState {
        /**
         * Возвращает верхнюю карту сброса.
         *
         * @return верхняя карта на столе
         */
        Card getTopCard();

        /**
         * Возвращает текущий активный цвет стола.
         *
         * @return активный цвет
         */
        CardColor getActiveColor();

        /**
         * Возвращает размер накопленного штрафа добора (например, от цепочки +2).
         *
         * @return количество штрафных карт
         */
        int getPendingDrawCount();
    }

    /**
     * Контекст выполнения эффекта сыгранной карты.
     */
    interface TurnContext {
        /**
         * Возвращает цвет стола непосредственно до хода этой картой.
         *
         * @return предыдущий активный цвет
         */
        CardColor getPreviousActiveColor();

        /**
         * Возвращает цвет, выбранный игроком для дикой карты (или {@code null}).
         *
         * @return выбранный цвет или {@code null}
         */
        CardColor getChosenColor();

        /**
         * Устанавливает новый активный цвет стола.
         *
         * @param color новый цвет
         */
        void setActiveColor(CardColor color);

        /**
         * Разворачивает направление хода (при 2 игроках действует как пропуск хода).
         */
        void reverseDirection();

        /**
         * Заставляет следующего игрока пропустить ход.
         */
        void skipNextPlayer();

        /**
         * Заставляет следующего игрока добрать карты и пропустить ход.
         *
         * @param count количество карт добора
         */
        void drawForNextPlayerAndSkip(int count);

        /**
         * Добавляет карты к накопленному штрафу добора (например, +2 поверх +2).
         *
         * @param count количество добавляемых карт
         */
        void addPendingDraw(int count);

        /**
         * Переводит партию в фазу оспаривания карты смены цвета (+4) с проверкой руки.
         *
         * @param baseDraw            число карт при согласии со штрафом
         * @param failedChallengeDraw число карт при неудачном оспаривании
         * @param previousColor       предыдущий активный цвет до хода
         */
        void initiateDrawChallenge(int baseDraw, int failedChallengeDraw, CardColor previousColor);

        /**
         * Возвращает индекс игрока, выложившего текущую карту.
         *
         * @return индекс текущего игрока
         */
        int getCurrentPlayerIndex();

        /**
         * Возвращает индекс следующего по текущему направлению игрока.
         *
         * @return индекс следующего игрока
         */
        int getNextPlayerIndex();

        /**
         * Возвращает общее число игроков за столом.
         *
         * @return количество игроков
         */
        int getPlayerCount();

        /**
         * Заставляет указанного игрока немедленно добрать заданное число карт.
         *
         * @param playerIndex индекс игрока
         * @param count       число добираемых карт
         */
        void drawCardsForPlayer(int playerIndex, int count);

        /**
         * Записывает произвольное событие в журнал партии от имени пользовательского эффекта.
         *
         * @param description описание сработавшего эффекта
         */
        void emitCustomEvent(String description);
    }

    /**
     * Возвращает отображаемое название эффекта или номинала карты.
     *
     * @return название эффекта
     */
    String getName();

    /**
     * Возвращает стоимость карты в очках для подсчёта в конце партии.
     *
     * @return количество очков
     */
    int getPoints();

    /**
     * Показывает, требует ли карта выбора нового цвета стола при розыгрыше.
     *
     * @return {@code true} для диких карт смены цвета
     */
    default boolean requiresColorChoice() {
        return false;
    }

    /**
     * Проверяет допустимость хода данной картой в текущем состоянии стола.
     *
     * @param self  сама карта
     * @param state состояние стола
     * @return {@code true}, если ход разрешён правилами
     */
    boolean canPlay(Card self, TableState state);

    /**
     * Применяет эффект карты в момент её розыгрыша.
     *
     * @param context контекст текущего хода
     */
    void apply(TurnContext context);
}
