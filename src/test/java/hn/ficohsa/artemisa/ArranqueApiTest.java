package hn.ficohsa.artemisa;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;


@SpringBootTest(properties = {
    "ARTEMISA_CIFRADO_LLAVE=1",
    "ARTEMISA_CIFRADO_PREFIJO=prueba",
    "ARTEMISA_ORACLE_URL=jdbc:oracle:thin:@//localhost:1521/prueba",
    "ARTEMISA_ORACLE_USUARIO=prueba",
    "ARTEMISA_ORACLE_CLAVE=prueba"
})
class ArranqueApiTest {
    @MockitoBean
    private DataSource origenDatos;

    @Test
    void creaElContextoConLosAdaptadoresOracle() {
    }
}
