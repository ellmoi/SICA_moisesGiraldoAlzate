package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.Objects;

/** Exporta una proyección autorizada de la ocupación registrada. */
public final class ExportacionSicaService {
    private final VisitaService visitas;
    private final AutorizacionService autorizacion;
    private final BitacoraAuditoriaRepository auditoria;

    public ExportacionSicaService(VisitaService visitas, AutorizacionService autorizacion,
            BitacoraAuditoriaRepository auditoria) {
        this.visitas = Objects.requireNonNull(visitas);
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.auditoria = Objects.requireNonNull(auditoria);
    }

    public int exportarIngresosAbiertos(Usuario actor, Persona.TipoPersona tipo, Path destino) throws IOException {
        var cuenta = autorizacion.exigirPermisoYObtenerCuenta(actor, "generar_reporte");
        Objects.requireNonNull(destino, "Selecciona el archivo CSV.");
        var filas = visitas.consultarIngresosAbiertos(actor, tipo);
        var generado = LocalDateTime.now();
        auditoria.registrar(new BitacoraAuditoria(null, cuenta, generado,
                "SOLICITUD_EXPORTACION_INGRESOS_ABIERTOS", "reportes", null,
                "Tipo: " + (tipo == null ? "todos" : tipo.name()) + ", filas consultadas: " + filas.size()));
        BufferedWriter salida = Files.newBufferedWriter(destino, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        try (salida) {
            salida.write("Visita,Nombre,Documento,Empresa,Tipo,Entrada registrada,Generado,Operador\r\n");
            for (var fila : filas) {
                var persona = fila.persona();
                salida.write(String.join(",",
                        celda(Integer.toString(fila.visitaId())), celda(persona.nombre()),
                        celda(persona.documentoIdentidad()), celda(persona.empresa() == null ? "" : persona.empresa().nombre()),
                        celda(persona.tipoPersona().name()), celda(fila.entradaRegistrada().toString()),
                        celda(generado.toString()), celda(cuenta.nombre())));
                salida.write("\r\n");
            }
        } catch (IOException ex) {
            try {
                Files.deleteIfExists(destino);
            } catch (IOException limpieza) {
                ex.addSuppressed(limpieza);
            }
            throw ex;
        }
        return filas.size();
    }

    static String celda(String valor) {
        String contenido = valor.stripLeading();
        if (!valor.isEmpty() && ("\t\r\n".indexOf(valor.charAt(0)) >= 0
                || (!contenido.isEmpty() && "=+-@＝＋－＠".indexOf(contenido.charAt(0)) >= 0))) {
            valor = "'" + valor;
        }
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }
}
