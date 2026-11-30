package com.zona_acme.application;

import com.zona_acme.domain.entity.Usuario;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Calcula alertas derivadas de ingresos abiertos sin modificar registros históricos. */
public final class AlertasAccesoService {
    private final VisitaService visitas;
    private final Clock reloj;

    public AlertasAccesoService(VisitaService visitas) {
        this(visitas, Clock.systemDefaultZone());
    }

    AlertasAccesoService(VisitaService visitas, Clock reloj) {
        this.visitas = Objects.requireNonNull(visitas);
        this.reloj = Objects.requireNonNull(reloj);
    }

    public List<AlertaPermanencia> consultarPermanenciasProlongadas(Usuario actor, Duration umbral) {
        if (umbral == null || umbral.isZero() || umbral.isNegative()) {
            throw new IllegalArgumentException("El umbral de permanencia debe ser positivo.");
        }
        return detectar(visitas.consultarIngresosAbiertos(actor, null), LocalDateTime.now(reloj), umbral);
    }

    static List<AlertaPermanencia> detectar(List<VisitaService.IngresoAbierto> ingresos,
            LocalDateTime ahora, Duration umbral) {
        return ingresos.stream()
                .filter(ingreso -> Duration.between(ingreso.entradaRegistrada(), ahora).compareTo(umbral) >= 0)
                .map(ingreso -> new AlertaPermanencia("PERMANENCIA:" + ingreso.visitaId(),
                        ingreso.visitaId(), ingreso.entradaRegistrada(),
                        Duration.between(ingreso.entradaRegistrada(), ahora)))
                .distinct()
                .toList();
    }

    public record AlertaPermanencia(String clave, int visitaId, LocalDateTime entradaRegistrada,
            Duration permanenciaRegistrada) {}
}
