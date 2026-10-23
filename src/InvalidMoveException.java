/**
 * Исключение, возникающее при попытке совершить недопустимый по правилам ход или действие.
 */
public class InvalidMoveException extends IllegalStateException {

    /**
     * Создаёт исключение с описанием причины нарушения правил.
     *
     * @param message текст ошибки
     */
    public InvalidMoveException(String message) {
        super(message);
    }
}
