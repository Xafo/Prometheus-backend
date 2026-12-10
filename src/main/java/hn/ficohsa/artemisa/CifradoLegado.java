package hn.ficohsa.artemisa;

import java.util.Locale;

record CifradoLegado(int llave, String prefijo) {
    String clave(String original) {
        return cifrar(cifrar(original));
    }

    private String cifrar(String texto) {
        int[] datos = (prefijo + texto).chars().toArray();
        for (int dato : datos) {
            if (dato > 255) throw new IllegalArgumentException("Carácter fuera de Latin-1.");
        }
        int k1 = 11 + llave % 233;
        int k2 = 7 + llave % 239;
        int k3 = 5 + llave % 241;
        int k4 = 3 + llave % 251;
        for (int pasada = 0; pasada < 2; pasada++) {
            for (int i = 1; i < datos.length; i++) datos[i] ^= datos[i - 1] ^ (k1 * datos[i - 1] % 256);
            for (int i = datos.length - 2; i >= 0; i--) datos[i] ^= datos[i + 1] ^ (k2 * datos[i + 1] % 256);
            for (int i = 2; i < datos.length; i++) datos[i] ^= datos[i - 2] ^ (k3 * datos[i - 1] % 256);
            for (int i = datos.length - 3; i >= 0; i--) datos[i] ^= datos[i + 2] ^ (k4 * datos[i + 1] % 256);
        }
        var resultado = new StringBuilder(datos.length * 3);
        for (int dato : datos) resultado.append(String.format(Locale.ROOT, "%03d", dato));
        return resultado.toString();
    }
}
