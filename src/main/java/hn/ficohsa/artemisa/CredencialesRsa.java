package hn.ficohsa.artemisa;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.MGF1ParameterSpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import org.springframework.stereotype.Component;

@Component
final class CredencialesRsa {
    private final KeyPair llaves;

    CredencialesRsa() throws GeneralSecurityException {
        var generador = KeyPairGenerator.getInstance("RSA");
        generador.initialize(2048);
        llaves = generador.generateKeyPair();
    }

    String publica() {
        return Base64.getEncoder().encodeToString(llaves.getPublic().getEncoded());
    }

    String descifrar(String entrada) {
        if (entrada == null || entrada.length() > 512) throw new IllegalArgumentException("Credencial no válida.");
        try {
            var cifrado = Cipher.getInstance("RSA/ECB/OAEPPadding");
            cifrado.init(Cipher.DECRYPT_MODE, llaves.getPrivate(),
                new OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
            return new String(cifrado.doFinal(Base64.getDecoder().decode(entrada)), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Credencial no válida.");
        }
    }
}
