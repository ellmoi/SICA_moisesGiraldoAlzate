package com.zona_acme.presentation.console;

import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.io.PrintStream;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Vigila las solicitudes del anfitrión conectado y avisa desde la consola. */
final class NotificadorConsola implements AutoCloseable {
    private static final long INTERVALO_SEGUNDOS = 2;
    private static final String ROL_GUARDA = "Guarda de Seguridad";
    private static final String ROL_FUNCIONARIO = "Funcionario de Empresa";
    private final Function<Usuario, List<Visita>> buscarPendientes;
    private final BiFunction<Usuario, Integer, Visita> buscarPorId;
    private final Usuario actor;
    private final PrintStream output;
    private final Set<Integer> solicitudesNotificadas = ConcurrentHashMap.newKeySet();
    private final Set<Integer> solicitudesDelGuarda = ConcurrentHashMap.newKeySet();
    private ScheduledExecutorService ejecutor;

    NotificadorConsola(VisitaService visitaService, Usuario actor, PrintStream output) {
        this(
                actor,
                output,
                exigirVisitaService(visitaService)::buscarPendientesDeAprobacion,
                (usuario, visitaId) ->
                        exigirVisitaService(visitaService).buscarPorId(usuario, visitaId));
    }

    NotificadorConsola(
            Usuario actor,
            PrintStream output,
            Function<Usuario, List<Visita>> buscarPendientes,
            BiFunction<Usuario, Integer, Visita> buscarPorId) {
        this.actor = Objects.requireNonNull(actor);
        this.output = Objects.requireNonNull(output);
        this.buscarPendientes = Objects.requireNonNull(buscarPendientes);
        this.buscarPorId = Objects.requireNonNull(buscarPorId);
    }

    private static VisitaService exigirVisitaService(VisitaService visitaService) {
        return Objects.requireNonNull(visitaService, "visitaService");
    }

    void iniciar() {
        if (!esFuncionario() && !esGuarda()) {
            return;
        }

        ejecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "sica-notificaciones");
            thread.setDaemon(true);
            return thread;
        });
        ejecutor.scheduleWithFixedDelay(
                this::actualizarUnaVez,
                INTERVALO_SEGUNDOS,
                INTERVALO_SEGUNDOS,
                TimeUnit.SECONDS);
    }

    void vigilarSolicitud(int visitaId) {
        if (esGuarda() && visitaId > 0) {
            solicitudesDelGuarda.add(visitaId);
        }
    }

    @Override
    public void close() {
        if (ejecutor != null) {
            ejecutor.shutdownNow();
        }
    }

    void actualizarUnaVez() {
        try {
            if (esFuncionario()) {
                notificarSolicitudesPendientes();
            }
            if (esGuarda()) {
                notificarDecisionesAlGuarda();
            }
        } catch (IllegalStateException | PersistenciaException | SecurityException exception) {
            output.println(
                    "\nNo se pudo actualizar las notificaciones: " + exception.getMessage());
            close();
        }
    }

    private void notificarSolicitudesPendientes() {
        for (Visita visita : buscarPendientes.apply(actor)) {
            if (solicitudesNotificadas.add(visita.id())) {
                output.println(
                        "\n[Nueva solicitud] Visita "
                                + visita.id()
                                + " para "
                                + visita.persona().nombre()
                                + " requiere tu decision.");
            }
        }
    }

    private void notificarDecisionesAlGuarda() {
        for (Integer visitaId : solicitudesDelGuarda) {
            Visita visita = buscarPorId.apply(actor, visitaId);
            if (!estaPendiente(visita.estado())) {
                output.println(
                        "\n[Actualizacion] La solicitud "
                                + visitaId
                                + " quedo en estado "
                                + visita.estado().nombreEnCatalogo()
                                + ".");
                solicitudesDelGuarda.remove(visitaId);
            }
        }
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
