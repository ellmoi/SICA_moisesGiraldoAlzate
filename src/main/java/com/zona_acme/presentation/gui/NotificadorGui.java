package com.zona_acme.presentation.gui;

import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/** Consulta en segundo plano las novedades del anfitrión y las comunica al panel. */
final class NotificadorGui implements AutoCloseable {
    private static final long INTERVALO_SEGUNDOS = 2;
    private static final String ROL_GUARDA = "Guarda de Seguridad";
    private static final String ROL_FUNCIONARIO = "Funcionario de Empresa";
    private final Function<Usuario, List<Visita>> buscarPendientes;
    private final BiFunction<Usuario, Integer, Visita> buscarPorId;
    private final Usuario actor;
    private final Consumer<String> notificar;
    private final Consumer<String> notificarError;
    private final Consumer<Visita> notificarDecision;
    private final Consumer<Visita> notificarSolicitud;
    private final Runnable alSincronizar;
    private final Set<String> eventosNotificados = ConcurrentHashMap.newKeySet();
    private final Set<Integer> solicitudesDelGuarda = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean actualizando = new AtomicBoolean(false);
    private volatile ScheduledExecutorService ejecutor;

    NotificadorGui(
            VisitaService visitaService,
            Usuario actor,
            Consumer<String> notificar,
            Consumer<String> notificarError,
            Consumer<Visita> notificarDecision) {
        this(visitaService, actor, notificar, notificarError, notificarDecision, () -> {});
    }

    NotificadorGui(
            VisitaService visitaService,
            Usuario actor,
            Consumer<String> notificar,
            Consumer<String> notificarError,
            Consumer<Visita> notificarDecision,
            Runnable alSincronizar) {
        this(visitaService, actor, notificar, notificarError, notificarDecision, v -> {}, alSincronizar);
    }

    NotificadorGui(
            VisitaService visitaService,
            Usuario actor,
            Consumer<String> notificar,
            Consumer<String> notificarError,
            Consumer<Visita> notificarDecision,
            Consumer<Visita> notificarSolicitud,
            Runnable alSincronizar) {
        this(
                actor,
                notificar,
                notificarError,
                exigirVisitaService(visitaService)::buscarPendientesDeAprobacion,
                (usuario, visitaId) ->
                        exigirVisitaService(visitaService).buscarPorId(usuario, visitaId),
                notificarDecision,
                notificarSolicitud,
                alSincronizar);
    }

    NotificadorGui(
            Usuario actor,
            Consumer<String> notificar,
            Consumer<String> notificarError,
            Function<Usuario, List<Visita>> buscarPendientes,
            BiFunction<Usuario, Integer, Visita> buscarPorId) {
        this(actor, notificar, notificarError, buscarPendientes, buscarPorId, visita -> {}, () -> {});
    }

    NotificadorGui(
            Usuario actor,
            Consumer<String> notificar,
            Consumer<String> notificarError,
            Function<Usuario, List<Visita>> buscarPendientes,
            BiFunction<Usuario, Integer, Visita> buscarPorId,
            Consumer<Visita> notificarDecision) {
        this(actor, notificar, notificarError, buscarPendientes, buscarPorId, notificarDecision, () -> {});
    }

    NotificadorGui(
            Usuario actor,
            Consumer<String> notificar,
            Consumer<String> notificarError,
            Function<Usuario, List<Visita>> buscarPendientes,
            BiFunction<Usuario, Integer, Visita> buscarPorId,
            Consumer<Visita> notificarDecision,
            Runnable alSincronizar) {
        this(actor, notificar, notificarError, buscarPendientes, buscarPorId, notificarDecision, v -> {}, alSincronizar);
    }

    NotificadorGui(
            Usuario actor,
            Consumer<String> notificar,
            Consumer<String> notificarError,
            Function<Usuario, List<Visita>> buscarPendientes,
            BiFunction<Usuario, Integer, Visita> buscarPorId,
            Consumer<Visita> notificarDecision,
            Consumer<Visita> notificarSolicitud,
            Runnable alSincronizar) {
        this.actor = Objects.requireNonNull(actor);
        this.notificar = Objects.requireNonNull(notificar);
        this.notificarError = Objects.requireNonNull(notificarError);
        this.buscarPendientes = Objects.requireNonNull(buscarPendientes);
        this.buscarPorId = Objects.requireNonNull(buscarPorId);
        this.notificarDecision = Objects.requireNonNull(notificarDecision);
        this.notificarSolicitud = Objects.requireNonNull(notificarSolicitud);
        this.alSincronizar = Objects.requireNonNull(alSincronizar);
    }

    private static VisitaService exigirVisitaService(VisitaService visitaService) {
        return Objects.requireNonNull(visitaService, "visitaService");
    }

    synchronized void iniciar() {
        if (!esFuncionario() && !esGuarda()) {
            return;
        }
        if (ejecutor != null && !ejecutor.isShutdown()) {
            return;
        }

        ejecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "sica-notificaciones-gui");
            thread.setDaemon(true);
            return thread;
        });
        ejecutor.scheduleWithFixedDelay(
                this::actualizarUnaVez,
                INTERVALO_SEGUNDOS,
                INTERVALO_SEGUNDOS,
                TimeUnit.SECONDS);
    }

    boolean activo() {
        return ejecutor != null && !ejecutor.isShutdown();
    }

    void vigilarSolicitud(int visitaId) {
        if (esGuarda() && visitaId > 0) {
            solicitudesDelGuarda.add(visitaId);
        }
    }

    @Override
    public synchronized void close() {
        if (ejecutor != null) {
            ejecutor.shutdownNow();
            ejecutor = null;
        }
    }

    void actualizarUnaVez() {
        if (!actualizando.compareAndSet(false, true)) {
            return;
        }
        try {
            boolean consulto = false;
            if (esFuncionario()) {
                notificarSolicitudesPendientes();
                consulto = true;
            }
            if (esGuarda()) {
                consulto = notificarDecisionesAlGuarda();
            }
            if (consulto) {
                alSincronizar.run();
            }
        } catch (IllegalStateException | PersistenciaException | SecurityException exception) {
            notificarError.accept(
                    "No se pudieron actualizar las notificaciones: " + exception.getMessage());
            close();
        } finally {
            actualizando.set(false);
        }
    }

    private void notificarSolicitudesPendientes() {
        for (Visita visita : buscarPendientes.apply(actor)) {
            String claveEvento = "PENDIENTE:" + visita.id() + ":" + visita.estado().name();
            if (eventosNotificados.add(claveEvento)) {
                notificar.accept(
                        "Nueva solicitud: visita "
                                + visita.id()
                                + " para "
                                + visita.persona().nombre()
                                + " requiere tu decision.");
                notificarSolicitud.accept(visita);
            }
        }
    }

    private boolean notificarDecisionesAlGuarda() {
        boolean consulto = false;
        for (Integer visitaId : solicitudesDelGuarda) {
            Visita visita = buscarPorId.apply(actor, visitaId);
            consulto = true;
            if (!estaPendiente(visita.estado())) {
                String claveEvento = "DECISION:" + visitaId + ":" + visita.estado().name();
                if (solicitudesDelGuarda.remove(visitaId) && eventosNotificados.add(claveEvento)) {
                    notificar.accept(
                            "La solicitud "
                                    + visitaId
                                    + " quedo en estado "
                                    + visita.estado().nombreEnCatalogo()
                                    + ".");
                    notificarDecision.accept(visita);
                }
            }
        }
        return consulto;
    }

    private boolean esFuncionario() {
        return actor.rol() != null && ROL_FUNCIONARIO.equals(actor.rol().nombre());
    }

    private boolean esGuarda() {
        return actor.rol() != null && ROL_GUARDA.equals(actor.rol().nombre());
    }

    private boolean estaPendiente(Visita.EstadoVisita estado) {
        return estado == Visita.EstadoVisita.PENDIENTE_APROBACION
                || estado == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO;
    }
}
