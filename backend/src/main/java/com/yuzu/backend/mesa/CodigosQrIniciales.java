package com.yuzu.backend.mesa;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Al arrancar, les pone su código QR a las mesas que todavía no tienen (las creadas antes de la carta digital). Las
 * mesas nuevas lo reciben al crearse (MesasService).
 */
@Component
public class CodigosQrIniciales implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CodigosQrIniciales.class);

    private final MesaRepository mesas;

    public CodigosQrIniciales(MesaRepository mesas) {
        this.mesas = mesas;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<Mesa> sinCodigo = mesas.findByCodigoQrIsNull();
        for (Mesa mesa : sinCodigo) {
            mesa.setCodigoQr(CodigosQr.nuevo());
        }
        mesas.saveAll(sinCodigo);
        if (!sinCodigo.isEmpty()) {
            log.info("Se crearon los códigos QR de {} mesas", sinCodigo.size());
        }
    }
}
