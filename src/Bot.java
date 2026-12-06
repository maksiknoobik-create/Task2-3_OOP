
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Автоматические игроки (боты), использующие единый {@link Random} партии.
 * Не содержат {@code switch} по типам карт и работают с любыми реализациями {@link CardEffect}.
 */
public interface Bot {

    /**
     * Возвращает отображаемое название стратегии бота.
     *
     * @return название стратегии
     */
    String getStrategyName();

    /**
     * Выполняет один ход бота в партии и возвращает порождённые события.
     *
     * @param game        игровой движок
     * @param playerIndex индекс бота
     * @return список событий хода
     */
    List<GameEvent> playTurn(Game game, int playerIndex);

    /**
     * Создаёт бота со случайным выбором допустимых ходов.
     *
     * @return случайный бот
     */
    static Bot random() {
        return new RandomBot();
    }

    /**
     * Создаёт тактического бота, предпочитающего сначала сбрасывать дорогие цветные карты.
     *
     * @return тактический бот
     */
    static Bot smart() {
        return new SmartBot();
    }

    /** Базовая логика хода бота, общая для разных стратегий. */
    abstract class AbstractBot implements Bot {

        private final double unoDeclareProbability;
        private final double unoCatchProbability;

        protected AbstractBot(double unoDeclareProbability, double unoCatchProbability) {
            this.unoDeclareProbability = unoDeclareProbability;
            this.unoCatchProbability = unoCatchProbability;
        }

        @Override
        public List<GameEvent> playTurn(Game game, int playerIndex) {
            List<GameEvent> events = new ArrayList<>();
            Random rng = game.getRandom();

            if (game.getPhase() == Game.Phase.AWAITING_CHALLENGE) {
                boolean challenge = shouldChallengeWildDrawFour(game, game.getPendingChallenge(), rng);
                events.addAll(game.respondToChallenge(playerIndex, challenge));
                return events;
            }

            Integer catchTarget = findUnoCatchTarget(game, playerIndex, rng);
            if (catchTarget != null) {
                events.addAll(game.catchForgottenUno(playerIndex, catchTarget));
            }

            List<Integer> playable = game.getPlayableCardIndices(playerIndex);
            if (!playable.isEmpty()) {
                int cardIndex = chooseCardIndex(game, playerIndex, playable, rng);
                Card card = game.getPlayer(playerIndex).getHand().get(cardIndex);
                CardColor color = card.requiresColorChoice() ? chooseColor(game, playerIndex, rng) : null;
                maybeDeclareUno(game, playerIndex, rng, events);
                events.addAll(game.playCard(playerIndex, cardIndex, color));
                return events;
            }

            if (game.getPendingDrawCount() > 0) {
                events.addAll(game.acceptPendingDraw(playerIndex));
                return events;
            }

            events.addAll(game.drawCard(playerIndex));
            if (game.getPhase() == Game.Phase.AFTER_DRAW && game.getCurrentPlayerIndex() == playerIndex) {
                Card drawn = game.getDrawnCardForDecision();
                CardColor color = drawn.requiresColorChoice() ? chooseColor(game, playerIndex, rng) : null;
                maybeDeclareUno(game, playerIndex, rng, events);
                events.addAll(game.playDrawnCard(playerIndex, color));
            }
            return events;
        }

        protected abstract int chooseCardIndex(Game game, int playerIndex, List<Integer> playable, Random rng);

        protected abstract CardColor chooseColor(Game game, int playerIndex, Random rng);

        protected abstract boolean shouldChallengeWildDrawFour(
                Game game, Game.ChallengeInfo challenge, Random rng);

        protected final void maybeDeclareUno(Game game, int playerIndex, Random rng, List<GameEvent> events) {
            Game.Player player = game.getPlayer(playerIndex);
            if (player.getHandSize() == 2 && !player.isUnoDeclared() && game.getPhase() == Game.Phase.PLAYING) {
                if (rng.nextDouble() < unoDeclareProbability) {
                    events.addAll(game.declareUno(playerIndex));
                }
            }
        }

        private Integer findUnoCatchTarget(Game game, int playerIndex, Random rng) {
            for (Game.Player p : game.getPlayers()) {
                if (p.getIndex() != playerIndex && p.isUnoCatchable() && rng.nextDouble() < unoCatchProbability) {
                    return p.getIndex();
                }
            }
            return null;
        }
    }

    /** Бот, выбирающий случайный допустимый ход и случайный цвет. */
    final class RandomBot extends AbstractBot {

        /** Создаёт случайного бота. */
        public RandomBot() {
            super(0.70, 0.75);
        }

        @Override
        public String getStrategyName() {
            return "Случайный бот";
        }

        @Override
        protected int chooseCardIndex(Game game, int playerIndex, List<Integer> playable, Random rng) {
            return playable.get(rng.nextInt(playable.size()));
        }

        @Override
        protected CardColor chooseColor(Game game, int playerIndex, Random rng) {
            CardColor[] colors = CardColor.values();
            return colors[rng.nextInt(colors.length)];
        }

        @Override
        protected boolean shouldChallengeWildDrawFour(Game game, Game.ChallengeInfo challenge, Random rng) {
            return rng.nextDouble() < 0.30;
        }
    }

    /** Тактический бот: сбрасывает дорогие цветные карты раньше диких и выбирает частый цвет в руке. */
    final class SmartBot extends AbstractBot {

        /** Создаёт тактического бота. */
        public SmartBot() {
            super(0.95, 0.90);
        }

        @Override
        public String getStrategyName() {
            return "Тактический бот";
        }

        @Override
        protected int chooseCardIndex(Game game, int playerIndex, List<Integer> playable, Random rng) {
            List<Card> hand = game.getPlayer(playerIndex).getHand();
            List<Integer> best = new ArrayList<>();
            int maxPriority = Integer.MIN_VALUE;

            for (int index : playable) {
                Card card = hand.get(index);
                int priority = (card.requiresColorChoice() ? 0 : 1000) + card.getPoints();
                if (priority > maxPriority) {
                    maxPriority = priority;
                    best.clear();
                    best.add(index);
                } else if (priority == maxPriority) {
                    best.add(index);
                }
            }
            return best.get(rng.nextInt(best.size()));
        }

        @Override
        protected CardColor chooseColor(Game game, int playerIndex, Random rng) {
            Map<CardColor, Integer> counts = new EnumMap<>(CardColor.class);
            for (CardColor c : CardColor.values()) {
                counts.put(c, 0);
            }
            for (Card card : game.getPlayer(playerIndex).getHand()) {
                if (card.getColor() != null) {
                    counts.merge(card.getColor(), 1, Integer::sum);
                }
            }
            int maxCount = -1;
            List<CardColor> bestColors = new ArrayList<>();
            for (Map.Entry<CardColor, Integer> entry : counts.entrySet()) {
                if (entry.getValue() > maxCount) {
                    maxCount = entry.getValue();
                    bestColors.clear();
                    bestColors.add(entry.getKey());
                } else if (entry.getValue() == maxCount) {
                    bestColors.add(entry.getKey());
                }
            }
            return bestColors.get(rng.nextInt(bestColors.size()));
        }

        @Override
        protected boolean shouldChallengeWildDrawFour(Game game, Game.ChallengeInfo challenge, Random rng) {
            int suspectCards = game.getPlayer(challenge.suspectIndex()).getHandSize();
            double prob = suspectCards >= 4 ? 0.50 : 0.20;
            return rng.nextDouble() < prob;
        }
    }
}
