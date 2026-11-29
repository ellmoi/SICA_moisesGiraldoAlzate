package com.zona_acme.application.automation;

import com.zona_acme.application.CredencialesDemostracion;
import com.zona_acme.domain.entity.Usuario;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Simulador controlado de actividad de demostración basado en {@link ProgramadorTareasSica}.
 *
 * <p>Salvaguardas obligatorias:
 * <ul>
 *   <li>Solo puede iniciarse cuando el entorno local tiene modo demostración explícitamente activo.</li>
 *   <li>Nunca se inicia automáticamente en producción ni borra registros existentes.</li>
 *   <li>Ejecuta ciclos verificables no destructivos (evaluación real de reglas e indicadores)
 *       respetando permisos RBAC del actor autenticado y sin falsificar evidencias.</li>
 * </ul>
 */
public final class SimuladorActividadControlado {

    public enum EstadoSimulador {
        DETENIDO, EN_EJECUCION, PAUSADO
    }

    public record SnapshotSimulador(
            EstadoSimulador estado,
            int ciclosEjecutados,
            int hallazgosUltimoCiclo,
            LocalDateTime ultimoCiclo,
            String mensaje) {}

    private static final String NOMBRE_TAREA = "simulador-demo-controlado";

    private final ProgramadorTareasSica programador;
    private final MotorReglasOperativasService motorReglas;
    private final boolean modoDemoHabilitado;
    private final AtomicReference<EstadoSimulador> estado = new AtomicReference<>(EstadoSimulador.DETENIDO);
    private final AtomicInteger ciclos = new AtomicInteger();
    private final AtomicInteger ultimoHallazgos = new AtomicInteger();
    private final AtomicReference<LocalDateTime> ultimoCiclo = new AtomicReference<>();
    private final AtomicReference<String> ultimoMensaje =
            new AtomicReference<>("Detenido. Solo disponible en entorno de demostración local.");

    public SimuladorActividadControlado(
            ProgramadorTareasSica programador,
            MotorReglasOperativasService motorReglas,
            CredencialesDemostracion credencialesDemo) {
        this(programador, motorReglas, esModoDemoActivo(credencialesDemo));
    }

    public SimuladorActividadControlado(
            ProgramadorTareasSica programador,
            MotorReglasOperativasService motorReglas,
            boolean modoDemoHabilitado) {
        this.programador = Objects.requireNonNull(programador);
        this.motorReglas = Objects.requireNonNull(motorReglas);
        this.modoDemoHabilitado = modoDemoHabilitado;
    }

    public boolean estaPermitidoEnEntorno() {
        return modoDemoHabilitado;
    }

    public void iniciar(Usuario actor, Duration periodo, Consumer<SnapshotSimulador> onCiclo) {
        if (!modoDemoHabilitado) {
            throw new IllegalStateException(
                    "El simulador controlado está deshabilitado fuera del modo demostración local.");
        }
        Objects.requireNonNull(actor, "Se requiere un usuario autenticado.");
        Duration intervalo = (periodo == null || periodo.toSeconds() < 5) ? Duration.ofSeconds(15) : periodo;
        estado.set(EstadoSimulador.EN_EJECUCION);
        ultimoMensaje.set("Simulación de monitoreo y reglas activa sobre registros demo (sin escrituras destructivas).");

        programador.programar(NOMBRE_TAREA, Duration.ZERO, intervalo, () -> {
            if (estado.get() != EstadoSimulador.EN_EJECUCION) {
                return;
            }
            var hallazgos = motorReglas.evaluar(actor, Duration.ofHours(4), Duration.ofHours(24));
            int n = ciclos.incrementAndGet();
            ultimoHallazgos.set(hallazgos.size());
            ultimoCiclo.set(LocalDateTime.now());
            ultimoMensaje.set("Ciclo #" + n + " verificado: " + hallazgos.size() + " hallazgo(s) operativo(s).");
            if (onCiclo != null) {
                onCiclo.accept(snapshot());
            }
        });
    }

    public void pausar() {
        if (estado.compareAndSet(EstadoSimulador.EN_EJECUCION, EstadoSimulador.PAUSADO)) {
            programador.pausar(NOMBRE_TAREA);
            ultimoMensaje.set("Simulador pausado por el operador.");
        }
    }

    public void reanudar() {
        if (estado.compareAndSet(EstadoSimulador.PAUSADO, EstadoSimulador.EN_EJECUCION)) {
            programador.reanudar(NOMBRE_TAREA);
            ultimoMensaje.set("Simulador reanudado.");
        }
    }

    public void detener() {
        programador.cancelar(NOMBRE_TAREA);
        estado.set(EstadoSimulador.DETENIDO);
        ultimoMensaje.set("Simulador detenido.");
    }

    public SnapshotSimulador snapshot() {
        return new SnapshotSimulador(
                estado.get(), ciclos.get(), ultimoHallazgos.get(), ultimoCiclo.get(), ultimoMensaje.get());
    }

    private static boolean esModoDemoActivo(CredencialesDemostracion demo) {
        if (demo == null) {
            return false;
        }
        return demo.paraRol("Superusuario").isPresent()
                || demo.paraRol("Supervisor de Seguridad").isPresent()
                || demo.paraRol("Guarda de Seguridad").isPresent()
                || demo.paraRol("Funcionario de Empresa").isPresent();
    }
}
