package il.ozer.assistant.voice;

/** מנוע הקשבה: המובנה ({@link Recognizer}) או של המערכת ({@link SystemRecognizer}). */
public interface Speech {
    enum State { IDLE, LOADING, LISTENING, PROCESSING }

    interface Listener {
        void onState(State state);

        /** עוצמת הקול 0..1, בערך 10 פעמים בשנייה. */
        void onLevel(float level);

        void onPartial(String text);

        /** הטקסט שזוהה (יכול להיות ריק). */
        void onFinal(String text);

        void onError(String message);
    }

    void start(Listener l, boolean beep, boolean longForm);

    void stop();

    void cancel();

    boolean listening();
}
