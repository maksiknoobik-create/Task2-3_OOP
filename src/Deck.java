
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * Колода добора и стопка сброса с перетасовкой сброса при исчерпании колоды
 * и фабрикой стандартной колоды из 108 карт.
 */
public final class Deck {

    /**
     * Результат добора одной карты из колоды.
     *
     * @param card            вытянутая карта или {@code null}, если карт больше нет
     * @param reshuffledCount число карт, возвращённых из сброса при перетасовке (0, если перетасовки не было)
     */
    public record DrawResult(Card card, int reshuffledCount) {
    }

    private final List<Card> drawPile;
    private final List<Card> discardPile;
    private final Random random;

    /**
     * Создаёт колоду из переданного списка карт и генератора случайных чисел.
     *
     * @param cards  исходные карты
     * @param random общий генератор случайных чисел партии
     */
    public Deck(List<Card> cards, Random random) {
        Objects.requireNonNull(cards, "Список карт не может быть null");
        this.random = Objects.requireNonNull(random, "Генератор случайных чисел не может быть null");
        this.drawPile = new ArrayList<>(cards);
        this.discardPile = new ArrayList<>();
    }

    /**
     * Создаёт стандартный набор из 108 карт «Уно».
     *
     * @return список из 108 карт
     */
    public static List<Card> createStandardCards() {
        List<Card> cards = new ArrayList<>(108);
        for (CardColor color : CardColor.values()) {
            cards.add(new Card(color, new StandardEffects.NumberEffect(0)));
            for (int number = 1; number <= 9; number++) {
                cards.add(new Card(color, new StandardEffects.NumberEffect(number)));
                cards.add(new Card(color, new StandardEffects.NumberEffect(number)));
            }
            for (int copy = 0; copy < 2; copy++) {
                cards.add(new Card(color, new StandardEffects.SkipEffect()));
                cards.add(new Card(color, new StandardEffects.ReverseEffect()));
                cards.add(new Card(color, new StandardEffects.DrawTwoEffect()));
            }
        }
        for (int i = 0; i < 4; i++) {
            cards.add(new Card(null, new StandardEffects.WildEffect()));
            cards.add(new Card(null, new StandardEffects.WildDrawFourEffect()));
        }
        return cards;
    }

    /**
     * Создаёт готовую стандартную колоду из 108 карт с указанным генератором.
     *
     * @param random генератор случайных чисел
     * @return новая колода {@link Deck}
     */
    public static Deck createStandard(Random random) {
        return new Deck(createStandardCards(), random);
    }

    /**
     * Перемешивает карты в колоде добора.
     */
    public void shuffle() {
        Collections.shuffle(drawPile, random);
    }

    /**
     * Вытягивает верхнюю карту из колоды. Если колода добора пуста,
     * автоматически возвращает все карты сброса (кроме верхней) и перемешивает их.
     *
     * @return результат добора
     */
    public DrawResult draw() {
        int reshuffled = 0;
        if (drawPile.isEmpty()) {
            reshuffled = reshuffleDiscardIntoDrawPile();
            if (drawPile.isEmpty()) {
                return new DrawResult(null, reshuffled);
            }
        }
        return new DrawResult(drawPile.remove(drawPile.size() - 1), reshuffled);
    }

    /**
     * Выкладывает карту наверх стопки сброса.
     *
     * @param card сыгранная карта
     */
    public void discard(Card card) {
        discardPile.add(Objects.requireNonNull(card, "Сбрасываемая карта не может быть null"));
    }

    /**
     * Возвращает карту в колоду добора и перемешивает её (используется при выборе стартовой карты).
     *
     * @param card возвращаемая карта
     */
    public void returnToDrawPileAndShuffle(Card card) {
        drawPile.add(Objects.requireNonNull(card, "Карта не может быть null"));
        shuffle();
    }

    /**
     * Возвращает верхнюю карту стопки сброса.
     *
     * @return верхняя карта или {@code null}, если сброс пуст
     */
    public Card getTopDiscard() {
        return discardPile.isEmpty() ? null : discardPile.get(discardPile.size() - 1);
    }

    /**
     * Возвращает число карт в колоде добора.
     *
     * @return размер колоды
     */
    public int getDrawPileSize() {
        return drawPile.size();
    }

    /**
     * Возвращает число карт в стопке сброса.
     *
     * @return размер сброса
     */
    public int getDiscardPileSize() {
        return discardPile.size();
    }

    private int reshuffleDiscardIntoDrawPile() {
        if (discardPile.size() <= 1) {
            return 0;
        }
        Card topCard = discardPile.remove(discardPile.size() - 1);
        int returned = discardPile.size();
        drawPile.addAll(discardPile);
        discardPile.clear();
        discardPile.add(topCard);
        shuffle();
        return returned;
    }
}
