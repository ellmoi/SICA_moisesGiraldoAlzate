package com.zona_acme.application.automation;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Planificador único de automatizaciones periódicas no destructivas sobre {@link ScheduledExecutorService}.
 * Ejecuta tareas fuera del hilo gráfico de JavaFX, controla excepciones por tarea,
 * soporta pausa/reanudación individual y garantiza el cierre limpio de hilos al finalizar sesión.
 * Nunca aprueba visitas automáticamente ni registra salidas ficticias.
 */
public final class ProgramadorTareasSica implements AutoCloseable {

    public record EstadoTarea(
            String nombre,
            Duration periodo,
            boolean activa,
            LocalDateTime ultimaEjecucion,
            long ejecucionesExitosas,
            long errores,
            String ultimoError) {}

    private static final class RegistroTarea {
        final String nombre;
        final Duration periodo;
        final Runnable accion;
        final AtomicBoolean pausada = new AtomicBoolean(false);
        final AtomicLong exitos = new AtomicLong();
        final AtomicLong errores = new AtomicLong();
        final AtomicReference<LocalDateTime> ultimaEjecucion = new AtomicReference<>();
        final AtomicReference<String> ultimoError = new AtomicReference<>();
        volatile ScheduledFuture<?> futuro;

        RegistroTarea(String nombre, Duration periodo, Runnable accion) {
            this.nombre = nombre;
            this.periodo = periodo;
            this.accion = accion;
        }

        EstadoTarea estado() {
            boolean activa = !pausada.get() && futuro != null && !futuro.isCancelled() && !futuro.isDone();
            return new EstadoTarea(
                    nombre, periodo, activa, ultimaEjecucion.get(),
                    exitos.get(), errores.get(), ultimoError.get());
        }
    }

    private final ScheduledExecutorService ejecutor;
    private final Map<String, RegistroTarea> tareas = new ConcurrentHashMap<>();
    private final AtomicBoolean cerrado = new AtomicBoolean(false);

    public ProgramadorTareasSica() {
        this.ejecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sica-programador-tareas");
            t.setDaemon(true);
            return t;
        });
    }

    /** Registra e inicia una tarea periódica no destructiva (reemplaza si el nombre ya existía). */
    public void programar(String nombre, Duration retrasoInicial, Duration periodo, Runnable accion) {
        if (cerrado.get()) {
            throw new IllegalStateException("El programador de tareas ya fue cerrado.");
        }
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre de la tarea es obligatorio.");
        }
        if (periodo == null || periodo.isZero() || periodo.isNegative()) {
            throw new IllegalArgumentException("El periodo debe ser positivo.");
        }
        Objects.requireNonNull(accion, "La acción programada es obligatoria.");

        String clave = nombre.trim();
        cancelar(clave);

        RegistroTarea reg = new RegistroTarea(clave, periodo, accion);
        long delayMs = retrasoInicial == null || retrasoInicial.isNegative() ? 0L : retrasoInicial.toMillis();
        long periodoMs = Math.max(250L, periodo.toMillis());
        reg.futuro = ejecutor.scheduleWithFixedDelay(() -> ejecutarSegura(reg), delayMs, periodoMs, TimeUnit.MILLISECONDS);
        tareas.put(clave, reg);
    }

    private void ejecutarSegura(RegistroTarea reg) {
        if (cerrado.get() || reg.pausada.get()) {
            return;
        }
        try {
            reg.accion.run();
            reg.ultimaEjecucion.set(LocalDateTime.now());
            reg.exitos.incrementAndGet();
            reg.ultimoError.set(null);
        } catch (RuntimeException ex) {
            reg.ultimaEjecucion.set(LocalDateTime.now());
            reg.errores.incrementAndGet();
            reg.ultimoError.set(ex.getClass().getSimpleName() + ": "
                    + (ex.getMessage() == null ? "error sin detalle" : ex.getMessage()));
        }
    }

    public boolean pausar(String nombre) {
        RegistroTarea reg = tareas.get(nombre);
        if (reg == null) {
            return false;
        }
        reg.pausada.set(true);
        return true;
    }

    public boolean reanudar(String nombre) {
        RegistroTarea reg = tareas.get(nombre);
        if (reg == null || cerrado.get()) {
            return false;
        }
        reg.pausada.set(false);
        return true;
    }

    public void cancelar(String nombre) {
        RegistroTarea previa = tareas.remove(nombre);
        if (previa != null && previa.futuro != null) {
            previa.futuro.cancel(false);
        }
    }

    public List<EstadoTarea> estados() {
        return tareas.values().stream()
                .map(RegistroTarea::estado)
                .sorted(java.util.Comparator.comparing(EstadoTarea::nombre))
                .toList();
    }

    public boolean estaCerrado() {
        return cerrado.get() || ejecutor.isShutdown();
    }

    @Override
    public void close() {
        if (cerrado.compareAndSet(false, true)) {
            tareas.values().forEach(reg -> {
                if (reg.futuro != null) {
                    reg.futuro.cancel(true);
                }
            });
            tareas.clear();
            ejecutor.shutdownNow();
            try {
                ejecutor.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
