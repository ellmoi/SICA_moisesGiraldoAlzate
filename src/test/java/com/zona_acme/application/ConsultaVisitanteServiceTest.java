package com.zona_acme.application;

import static com.zona_acme.application.ConsultaVisitanteService.Resultado.*;
import static org.junit.jupiter.api.Assertions.*;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import com.zona_acme.domain.repository.ConsultaVisitanteRepository.SituacionVisita;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ConsultaVisitanteServiceTest {
    private final Clock reloj = Clock.fixed(Instant.parse("2026-11-30T13:00:00Z"), ZoneId.systemDefault());
    private final LocalDateTime ahora = LocalDateTime.now(reloj);
    private final CredencialQrService qr = new CredencialQrService(new byte[32], reloj);
    private final Persona persona = new Persona(1, "Visitante de prueba", "123456", null,
            Persona.TipoPersona.INVITADO, Persona.EstadoAcceso.ACTIVO, null);

    @Test
    void documentoSinQrYQrInvalidoNuncaConsultanDatos() {
        var servicio = new ConsultaVisitanteService((id, documento) -> fail("Consulta inesperada"), qr, reloj);
        assertEquals(DOCUMENTO_INVALIDO, servicio.consultar("123 45", null));
        assertEquals(VERIFICACION_REQUERIDA, servicio.consultar("123456", null));
        assertEquals(VERIFICACION_REQUERIDA, servicio.consultar("654321", null));
        for (int intento = 0; intento < 8; intento++) {
            assertEquals(NO_DISPONIBLE, servicio.consultar("123456", "qr-invalido"));
        }
        assertEquals(INTENTOS_AGOTADOS, servicio.consultar("123456", token()));
    }

    @Test
    void informaSoloElEstadoDeLaVisitaVinculadaTrasVerificar() {
        Map<EstadoVisita, ConsultaVisitanteService.Resultado> esperados = Map.of(
                EstadoVisita.APROBADO, APROBADA,
                EstadoVisita.PENDIENTE_APROBACION, PENDIENTE,
                EstadoVisita.RECHAZADO, RECHAZADA,
                EstadoVisita.EXPIRADO, FUERA_DE_VIGENCIA,
                EstadoVisita.DENTRO, INGRESO_REGISTRADO,
                EstadoVisita.FUERA, FINALIZADA);
        esperados.forEach((estado, esperado) -> {
            var servicio = new ConsultaVisitanteService((id, documento) ->
                    id == 42 && "123456".equals(documento)
                            ? Optional.of(new SituacionVisita(estado, ahora, estado == EstadoVisita.DENTRO, true))
                            : Optional.empty(), qr, reloj);
            assertEquals(esperado, servicio.consultar(" 123456 ", token()));
            assertEquals(NO_DISPONIBLE, servicio.consultar("654321", token()));
        });
    }

    @Test
    void distingueProgramacionYRestriccionYPropagaFalloDeConexion() {
        var futura = new ConsultaVisitanteService((id, doc) ->
                Optional.of(new SituacionVisita(EstadoVisita.APROBADO, ahora.plusHours(2), false, true)), qr, reloj);
        var restringida = new ConsultaVisitanteService((id, doc) ->
                Optional.of(new SituacionVisita(EstadoVisita.APROBADO, ahora, false, false)), qr, reloj);
        var desconectada = new ConsultaVisitanteService((id, doc) -> {
            throw new PersistenciaException("Conexión no disponible", new IllegalStateException());
        }, qr, reloj);
        assertEquals(PROGRAMADA, futura.consultar("123456", token()));
        assertEquals(ACCESO_RESTRINGIDO, restringida.consultar("123456", token()));
        assertThrows(PersistenciaException.class, () -> desconectada.consultar("123456", token()));
    }

    @Test
    void limitaIntentosConcurrentesSinDejarPasarMasDeOchoConsultas() throws Exception {
        var servicio = new ConsultaVisitanteService((id, documento) ->
                id == 42 && "123456".equals(documento)
                        ? Optional.of(new SituacionVisita(
                                EstadoVisita.APROBADO, ahora, false, true))
                        : Optional.empty(),
                qr,
                reloj);
        String token = token();
        CountDownLatch inicio = new CountDownLatch(1);
        ExecutorService ejecutor = Executors.newFixedThreadPool(20);
        try {
            List<Future<ConsultaVisitanteService.Resultado>> tareas = new ArrayList<>();
            for (int indice = 0; indice < 20; indice++) {
                tareas.add(ejecutor.submit(() -> {
                    inicio.await();
                    return servicio.consultar("123456", token);
                }));
            }
            inicio.countDown();

            long aprobadas = 0;
            long agotadas = 0;
            for (Future<ConsultaVisitanteService.Resultado> tarea : tareas) {
                var resultado = tarea.get(5, TimeUnit.SECONDS);
                if (resultado == ConsultaVisitanteService.Resultado.APROBADA) {
                    aprobadas++;
                } else if (resultado == ConsultaVisitanteService.Resultado.INTENTOS_AGOTADOS) {
                    agotadas++;
                }
            }

            assertEquals(8, aprobadas);
            assertEquals(12, agotadas);
        } finally {
            ejecutor.shutdownNow();
            assertTrue(ejecutor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private String token() {
        return qr.generarParaVisita(new Visita(42, persona, ahora, null, null,
                EstadoVisita.APROBADO, null, null, null)).token();
    }
}
