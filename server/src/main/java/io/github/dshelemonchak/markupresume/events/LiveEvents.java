package io.github.dshelemonchak.markupresume.events;

import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * The open event streams of the signed-in users, as the Node app's /api/v1/events keeps them: a change to a CV
 * goes only to the streams of its owner (ADR-0027), and so does a change to their Claude connections.
 */
@Component
public class LiveEvents {

    /** No timeout: the stream stays open until the client closes it, as the Node app's does. */
    private static final long NO_TIMEOUT = 0;

    private final Set<OpenStream> streams = ConcurrentHashMap.newKeySet();

    /** A stream that is open now, and the user it belongs to. */
    private record OpenStream(UUID userId, SseEmitter emitter) {}

    /** A new stream for this user; its first event says it is open. */
    public SseEmitter openStream(UUID userId) {
        OpenStream stream = new OpenStream(userId, new SseEmitter(NO_TIMEOUT));
        streams.add(stream);
        stream.emitter().onCompletion(() -> streams.remove(stream));
        stream.emitter().onTimeout(() -> streams.remove(stream));
        stream.emitter().onError(failure -> streams.remove(stream));
        send(stream, "ready");
        return stream.emitter();
    }

    /** A Claude of this user came, went or acted: only their streams hear it, as only they see their Claude. */
    public void claudeChanged(UUID userId) {
        streams.stream()
                .filter(stream -> stream.userId().equals(userId))
                .forEach(stream -> send(stream, "claude-changed"));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void sendToTheOwnersStreams(ResumeChanged changed) {
        streams.stream()
                .filter(stream -> stream.userId().equals(changed.ownerId()))
                .forEach(stream -> send(stream, "resume-changed"));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void sendToTheOwnersStreams(ApplicationsChanged changed) {
        streams.stream()
                .filter(stream -> stream.userId().equals(changed.ownerId()))
                .forEach(stream -> send(stream, "applications-changed"));
    }

    /** Keeps the streams from being closed as idle by whatever sits between the client and this server. */
    @Scheduled(fixedRate = 25_000)
    void ping() {
        streams.forEach(stream -> send(stream, "ping"));
    }

    private void send(OpenStream stream, String event) {
        try {
            stream.emitter().send(SseEmitter.event().name(event).data("{}"));
        } catch (IOException | IllegalStateException gone) {
            // The client is gone, or the stream was closed between the two: nothing to tell it any more.
            streams.remove(stream);
        }
    }
}
