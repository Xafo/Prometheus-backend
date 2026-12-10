package hn.ficohsa.artemisa;

import java.sql.SQLException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
final class ErroresOracle {
    private static final Logger LOG = LoggerFactory.getLogger(ErroresOracle.class);

    @ExceptionHandler(DataAccessException.class)
    ProblemDetail problema(DataAccessException error) {
        String referencia = UUID.randomUUID().toString();
        Throwable causa = error.getMostSpecificCause();
        String oracle = causa instanceof SQLException sql && sql.getErrorCode() > 0
            ? "ORA-%05d".formatted(sql.getErrorCode()) : null;
        var origen = java.util.Arrays.stream(error.getStackTrace())
            .filter(s -> s.getClassName().startsWith("hn.ficohsa.artemisa.") && !s.getClassName().contains("$$"))
            .limit(3).toList();
        LOG.warn("Referencia {}: error Oracle {} en {}.", referencia, oracle, origen);
        var detalle = ProblemDetail.forStatus(HttpStatus.BAD_GATEWAY);
        detalle.setTitle("Oracle no pudo completar la operación.");
        detalle.setProperty("codigo", "ERROR_ORACLE");
        detalle.setProperty("referencia", referencia);
        if (oracle != null) detalle.setProperty("oracle", oracle);
        return detalle;
    }
}
