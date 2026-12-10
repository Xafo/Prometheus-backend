package hn.ficohsa.artemisa.emisor.aplicacion;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DocumentoEmisorTest {
    @Test
    void normalizaDocumentosValidos() {
        assertEquals("0000000000001", DocumentoEmisor.normalizar("identidad", "0000-0000-00001").orElseThrow());
        assertEquals("00000000000001", DocumentoEmisor.normalizar("rtn", " 00000000000001 ").orElseThrow());
        assertEquals("AB1234", DocumentoEmisor.normalizar("extranjero", " ab-1234 ").orElseThrow());
    }

    @Test
    void rechazaLongitudesIncorrectasYTiposDesconocidos() {
        assertTrue(DocumentoEmisor.normalizar("identidad", "00000000000001").isEmpty());
        assertTrue(DocumentoEmisor.normalizar("extranjero", "AB/1234").isEmpty());
        assertTrue(DocumentoEmisor.normalizar("otro", "0000000000001").isEmpty());
        assertTrue(DocumentoEmisor.normalizar(null, null).isEmpty());
    }
}
