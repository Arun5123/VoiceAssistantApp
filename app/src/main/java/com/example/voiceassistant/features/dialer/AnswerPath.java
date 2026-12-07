package com.example.voiceassistant.features.dialer;

/** Which way call answering touches the call: through the in-call service when Jarvis is the phone app, else the old telecom calls. */
public final class AnswerPath {
    private AnswerPath() {}

    public enum Path { IN_CALL, TELECOM }

    /**
     * @param isDefaultDialer Jarvis holds the dialer role
     * @param serviceBound    the in-call service is connected right now
     * @param hasRingingCall  the service holds a ringing call
     */
    public static Path choose(boolean isDefaultDialer, boolean serviceBound, boolean hasRingingCall) {
        return isDefaultDialer && serviceBound && hasRingingCall ? Path.IN_CALL : Path.TELECOM;
    }
}
