package com.zona_acme.presentation.gui;

import java.nio.charset.StandardCharsets;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Codificador compacto de codigos QR (ISO/IEC 18004, modo Byte, correccion de errores Nivel M,
 * versiones 1 a 6, hasta 106 bytes) en Java puro sin dependencias externas.
 */
final class GeneradorQrSica {
    private static final int[] CAPACIDAD_DATOS_M = {0, 16, 28, 44, 64, 86, 108};
    private static final int[] ECC_POR_BLOQUE_M = {0, 10, 16, 26, 18, 24, 16};
    private static final int[] NUM_BLOQUES_M = {0, 1, 1, 1, 2, 2, 4};
    private static final int[] ALINEACION_V = {0, 0, 18, 22, 26, 30, 34};

    private GeneradorQrSica() {}

    static boolean[][] generarMatriz(String contenido) {
        if (contenido == null || contenido.isBlank()) {
            throw new IllegalArgumentException("El contenido del código QR es obligatorio.");
        }
        byte[] bytes = contenido.getBytes(StandardCharsets.UTF_8);
        int version = elegirVersion(bytes.length);
        int tamano = version * 4 + 17;

        byte[] flujoDatos = construirFlujoDatos(bytes, version);
        byte[] palabrasFinales = agregarCorreccionErrores(flujoDatos, version);

        boolean[][] mejor = null;
        int menorPenalizacion = Integer.MAX_VALUE;
        for (int mascara = 0; mascara < 8; mascara++) {
            boolean[][] modulos = new boolean[tamano][tamano];
            boolean[][] funcion = new boolean[tamano][tamano];
            dibujarPatronesFuncion(modulos, funcion, version);
            colocarDatos(modulos, funcion, palabrasFinales);
            aplicarMascara(modulos, funcion, mascara);
            dibujarInformacionFormato(modulos, funcion, mascara);
            int penalizacion = calcularPenalizacion(modulos);
            if (penalizacion < menorPenalizacion) {
                menorPenalizacion = penalizacion;
                mejor = modulos;
            }
        }
        return mejor;
    }

    static Canvas renderizarEnCanvas(String contenido, int tamanoPx) {
        boolean[][] matriz = generarMatriz(contenido);
        int n = matriz.length;
        int margenModulos = 4;
        int totalModulos = n + margenModulos * 2;
        double escala = Math.max(2.0, Math.floor((double) tamanoPx / totalModulos));
        double lado = totalModulos * escala;

        Canvas canvas = new Canvas(lado, lado);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(Color.WHITE);
        gc.fillRect(0, 0, lado, lado);
        gc.setFill(Color.web("#111c30"));
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (matriz[y][x]) {
                    gc.fillRect((x + margenModulos) * escala, (y + margenModulos) * escala, escala, escala);
                }
            }
        }
        return canvas;
    }

    private static int elegirVersion(int longitudBytes) {
        int bitsNecesarios = 4 + 8 + longitudBytes * 8;
        for (int v = 1; v <= 6; v++) {
            if (bitsNecesarios <= CAPACIDAD_DATOS_M[v] * 8) {
                return v;
            }
        }
        throw new IllegalArgumentException(
                "El contenido excede la capacidad máxima soportada para el código QR (" + longitudBytes + " bytes).");
    }

    private static byte[] construirFlujoDatos(byte[] bytes, int version) {
        int capacidad = CAPACIDAD_DATOS_M[version];
        byte[] salida = new byte[capacidad];
        int bitPos = 0;

        // Modo Byte (0100) + longitud en 8 bits
        bitPos = escribirBits(salida, bitPos, 0b0100, 4);
        bitPos = escribirBits(salida, bitPos, bytes.length, 8);
        for (byte b : bytes) {
            bitPos = escribirBits(salida, bitPos, b & 0xFF, 8);
        }
        // Terminador (hasta 4 ceros)
        int maxBits = capacidad * 8;
        int terminador = Math.min(4, maxBits - bitPos);
        bitPos = escribirBits(salida, bitPos, 0, terminador);
        // Relleno al limite de byte
        if (bitPos % 8 != 0) {
            bitPos += 8 - (bitPos % 8);
        }
        // Bytes de relleno alternos 0xEC, 0x11
        int indiceByte = bitPos / 8;
        boolean alterno = true;
        while (indiceByte < capacidad) {
            salida[indiceByte++] = (byte) (alterno ? 0xEC : 0x11);
            alterno = !alterno;
        }
        return salida;
    }

    private static int escribirBits(byte[] destino, int bitPos, int valor, int cantidad) {
        for (int i = cantidad - 1; i >= 0; i--) {
            if (((valor >>> i) & 1) != 0) {
                destino[bitPos / 8] |= (byte) (1 << (7 - (bitPos % 8)));
            }
            bitPos++;
        }
        return bitPos;
    }

    private static byte[] agregarCorreccionErrores(byte[] datos, int version) {
        int numBloques = NUM_BLOQUES_M[version];
        int eccLen = ECC_POR_BLOQUE_M[version];
        int baseLen = datos.length / numBloques;
        int bloquesLargos = datos.length % numBloques;
        int bloquesCortos = numBloques - bloquesLargos;

        byte[][] bloquesDatos = new byte[numBloques][];
        byte[][] bloquesEcc = new byte[numBloques][];
        byte[] generador = polinomioGenerador(eccLen);

        int offset = 0;
        for (int i = 0; i < numBloques; i++) {
            int len = baseLen + (i >= bloquesCortos ? 1 : 0);
            bloquesDatos[i] = new byte[len];
            System.arraycopy(datos, offset, bloquesDatos[i], 0, len);
            offset += len;
            bloquesEcc[i] = calcularReedSolomon(bloquesDatos[i], generador);
        }

        byte[] resultado = new byte[datos.length + numBloques * eccLen];
        int pos = 0;
        int maxDataLen = baseLen + (bloquesLargos > 0 ? 1 : 0);
        for (int i = 0; i < maxDataLen; i++) {
            for (int b = 0; b < numBloques; b++) {
                if (i < bloquesDatos[b].length) {
                    resultado[pos++] = bloquesDatos[b][i];
                }
            }
        }
        for (int i = 0; i < eccLen; i++) {
            for (int b = 0; b < numBloques; b++) {
                resultado[pos++] = bloquesEcc[b][i];
            }
        }
        return resultado;
    }

    private static byte[] polinomioGenerador(int grado) {
        byte[] coef = new byte[grado];
        coef[grado - 1] = 1;
        int raiz = 1;
        for (int i = 0; i < grado; i++) {
            for (int j = 0; j < coef.length; j++) {
                coef[j] = (byte) gfMultiplicar(coef[j] & 0xFF, raiz);
                if (j + 1 < coef.length) {
                    coef[j] ^= coef[j + 1];
                }
            }
            raiz = gfMultiplicar(raiz, 0x02);
        }
        return coef;
    }

    private static byte[] calcularReedSolomon(byte[] datos, byte[] generador) {
        byte[] resto = new byte[generador.length];
        for (byte b : datos) {
            int factor = (b ^ resto[0]) & 0xFF;
            System.arraycopy(resto, 1, resto, 0, resto.length - 1);
            resto[resto.length - 1] = 0;
            for (int i = 0; i < generador.length; i++) {
                resto[i] ^= (byte) gfMultiplicar(generador[i] & 0xFF, factor);
            }
        }
        return resto;
    }

    private static int gfMultiplicar(int x, int y) {
        int z = 0;
        for (int i = 7; i >= 0; i--) {
            z = (z << 1) ^ ((z >>> 7) * 0x11D);
            z ^= ((y >>> i) & 1) * x;
        }
        return z;
    }

    private static void dibujarPatronesFuncion(boolean[][] m, boolean[][] f, int version) {
        int n = m.length;
        // Timing patterns
        for (int i = 0; i < n; i++) {
            marcar(m, f, 6, i, i % 2 == 0);
            marcar(m, f, i, 6, i % 2 == 0);
        }
        // 3 finder patterns
        dibujarFinder(m, f, 3, 3);
        dibujarFinder(m, f, n - 4, 3);
        dibujarFinder(m, f, 3, n - 4);
        // Alignment pattern (versiones 2-6 tienen un unico patron en [pos, pos])
        int align = ALINEACION_V[version];
        if (align > 0) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    int dist = Math.max(Math.abs(dx), Math.abs(dy));
                    marcar(m, f, align + dx, align + dy, dist != 1);
                }
            }
        }
        // Reservar informacion de formato y modulo oscuro
        dibujarInformacionFormato(m, f, 0);
    }

    private static void dibujarFinder(boolean[][] m, boolean[][] f, int cx, int cy) {
        int n = m.length;
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                int x = cx + dx;
                int y = cy + dy;
                if (x >= 0 && x < n && y >= 0 && y < n) {
                    int dist = Math.max(Math.abs(dx), Math.abs(dy));
                    marcar(m, f, x, y, dist != 2 && dist != 4);
                }
            }
        }
    }

    private static void dibujarInformacionFormato(boolean[][] m, boolean[][] f, int mascara) {
        int n = m.length;
        // ECC Level M = 00 -> datos = (00 << 3) | mascara
        int datos = mascara & 0x07;
        int rem = datos;
        for (int i = 0; i < 10; i++) {
            rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        }
        int bits = ((datos << 10) | rem) ^ 0x5412;

        for (int i = 0; i <= 5; i++) {
            marcar(m, f, 8, i, bit(bits, i));
        }
        marcar(m, f, 8, 7, bit(bits, 6));
        marcar(m, f, 8, 8, bit(bits, 7));
        marcar(m, f, 7, 8, bit(bits, 8));
        for (int i = 9; i < 15; i++) {
            marcar(m, f, 14 - i, 8, bit(bits, i));
        }
        for (int i = 0; i < 8; i++) {
            marcar(m, f, n - 1 - i, 8, bit(bits, i));
        }
        for (int i = 8; i < 15; i++) {
            marcar(m, f, 8, n - 15 + i, bit(bits, i));
        }
        marcar(m, f, 8, n - 8, true); // Modulo oscuro obligatorio
    }

    private static void colocarDatos(boolean[][] m, boolean[][] f, byte[] palabras) {
        int n = m.length;
        int bitIdx = 0;
        int totalBits = palabras.length * 8;
        for (int derecha = n - 1; derecha >= 1; derecha -= 2) {
            if (derecha == 6) {
                derecha = 5;
            }
            for (int vert = 0; vert < n; vert++) {
                for (int j = 0; j < 2; j++) {
                    int x = derecha - j;
                    boolean subir = ((derecha + 1) & 2) == 0;
                    int y = subir ? n - 1 - vert : vert;
                    if (!f[y][x] && bitIdx < totalBits) {
                        m[y][x] = ((palabras[bitIdx / 8] >>> (7 - (bitIdx % 8))) & 1) != 0;
                        bitIdx++;
                    }
                }
            }
        }
    }

    private static void aplicarMascara(boolean[][] m, boolean[][] f, int mascara) {
        int n = m.length;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (f[y][x]) {
                    continue;
                }
                boolean invertir = switch (mascara) {
                    case 0 -> (x + y) % 2 == 0;
                    case 1 -> y % 2 == 0;
                    case 2 -> x % 3 == 0;
                    case 3 -> (x + y) % 3 == 0;
                    case 4 -> (x / 3 + y / 2) % 2 == 0;
                    case 5 -> (x * y) % 2 + (x * y) % 3 == 0;
                    case 6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0;
                    case 7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0;
                    default -> false;
                };
                if (invertir) {
                    m[y][x] = !m[y][x];
                }
            }
        }
    }

    private static int calcularPenalizacion(boolean[][] m) {
        int n = m.length;
        int puntos = 0;
        // Regla 1: rachas horizontales y verticales >= 5
        for (int y = 0; y < n; y++) {
            int racha = 1;
            for (int x = 1; x < n; x++) {
                if (m[y][x] == m[y][x - 1]) {
                    racha++;
                    if (racha == 5) {
                        puntos += 3;
                    } else if (racha > 5) {
                        puntos++;
                    }
                } else {
                    racha = 1;
                }
            }
        }
        for (int x = 0; x < n; x++) {
            int racha = 1;
            for (int y = 1; y < n; y++) {
                if (m[y][x] == m[y - 1][x]) {
                    racha++;
                    if (racha == 5) {
                        puntos += 3;
                    } else if (racha > 5) {
                        puntos++;
                    }
                } else {
                    racha = 1;
                }
            }
        }
        // Regla 2: bloques 2x2 del mismo color
        for (int y = 0; y < n - 1; y++) {
            for (int x = 0; x < n - 1; x++) {
                boolean c = m[y][x];
                if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) {
                    puntos += 3;
                }
            }
        }
        return puntos;
    }

    private static void marcar(boolean[][] m, boolean[][] f, int x, int y, boolean oscuro) {
        m[y][x] = oscuro;
        f[y][x] = true;
    }

    private static boolean bit(int valor, int indice) {
        return ((valor >>> indice) & 1) != 0;
    }
}
