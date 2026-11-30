package com.zona_acme.application.automation;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Bus interno de eventos operativos confirmados basado en el patrón Observer.
 * Emite únicamente eventos publicados tras la confirmación de una operación/transacción,
 * evita duplicados por clave estable y conserva un historial acotado en memoria.
 * No requiere infraestructura externa (Kafka/RabbitMQ) y no promete entrega entre procesos.
 */
public final class EventoOperativoBus {

    public enum TipoEvento {
        ENTRADA_REGISTRADA,
        SALIDA_REGISTRADA,
        SOLICITUD_CREADA,
        SOLICITUD_APROBADA,
        SOLICITUD_RECHAZADA,
        INCIDENTE_REGISTRADO,
        CREDENCIAL_MODIFICADA,
        RELEVO_CONFIRMADO
    }

    public record EventoOperativo(
            String claveUnica,
            TipoEvento tipo,
            Integer registroId,
            String actorNombre,
            LocalDateTime fechaConfirmacion,
            String resumen) {
        public EventoOperativo {
            if (claveUnica == null || claveUnica.isBlank()) {
                throw new IllegalArgumentException("La clave única del evento es obligatoria.");
            }
            Objects.requireNonNull(tipo, "El tipo de evento es obligatorio.");
            Objects.requireNonNull(fechaConfirmacion, "La fecha de confirmación es obligatoria.");
            resumen = resumen == null ? "" : resumen.strip();
            actorNombre = actorNombre == null ? "" : actorNombre.strip();
        }
    }

    private static final int MAX_HISTORIAL = 200;
    private static final int MAX_CLAVES = 1000;

    private final CopyOnWriteArrayList<Consumer<EventoOperativo>> observadores = new CopyOnWriteArrayList<>();
    private final Set<String> clavesEmitidas = ConcurrentHashMap.newKeySet();
    private final Deque<String> ordenClaves = new ArrayDeque<>();
    private final Deque<EventoOperativo> historial = new ArrayDeque<>();

    /** Registra un observador y devuelve una acción para cancelar su suscripción. */
    public AutoCloseable suscribir(Consumer<EventoOperativo> observador) {
        Objects.requireNonNull(observador, "El observador es obligatorio.");
        observadores.add(observador);
        return () -> observadores.remove(observador);
    }

    /**
     * Publica un evento ya confirmado evitando duplicados por claveUnica.
     *
     * @return {@code true} si el evento era nuevo y se notificó; {@code false} si ya existía.
     */
    public boolean publicarConfirmado(EventoOperativo evento) {
        Objects.requireNonNull(evento, "El evento operativo es obligatorio.");
        synchronized (this) {
            if (!clavesEmitidas.add(evento.claveUnica())) {
                return false;
            }
            ordenClaves.addLast(evento.claveUnica());
            while (ordenClaves.size() > MAX_CLAVES) {
                String antigua = ordenClaves.removeFirst();
                clavesEmitidas.remove(antigua);
            }
            historial.addFirst(evento);
            while (historial.size() > MAX_HISTORIAL) {
                historial.removeLast();
            }
        }
        for (Consumer<EventoOperativo> obs : observadores) {
            try {
                obs.accept(evento);
            } catch (RuntimeException ex) {
                System.getLogger(EventoOperativoBus.class.getName()).log(
                        System.Logger.Level.WARNING, "Error controlado en observador de eventos operativos", ex);
            }
        }
        return true;
    }

    public synchronized List<EventoOperativo> historialReciente() {
        return List.copyOf(historial);
    }

    public int cantidadObservadores() {
        return observadores.size();
    }
}
