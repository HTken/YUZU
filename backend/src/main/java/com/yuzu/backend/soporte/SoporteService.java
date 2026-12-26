package com.yuzu.backend.soporte;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.yuzu.backend.auth.EmisorSesion;
import com.yuzu.backend.auth.LoginResponse;
import com.yuzu.backend.config.SesionActual;
import com.yuzu.backend.config.Tiempo;
import com.yuzu.backend.plataforma.AdministradorPlataforma;
import com.yuzu.backend.plataforma.AdministradorPlataformaRepository;
import com.yuzu.backend.restaurante.Restaurante;
import com.yuzu.backend.restaurante.RestauranteRepository;
import com.yuzu.backend.usuario.Usuario;
import com.yuzu.backend.usuario.UsuarioRepository;

/**
 * Entrar al sistema de un cliente para darle soporte, sin contraseñas compartidas: la consola pide un código de un solo
 * uso, abre la página del cliente con él y ahí se cambia por una sesión de administrador a nombre de "Soporte YUZU".
 */
@Service
public class SoporteService {

    private static final Logger log = LoggerFactory.getLogger(SoporteService.class);

    private final AccesoSoporteRepository accesos;
    private final RestauranteRepository restaurantes;
    private final UsuarioRepository usuarios;
    private final AdministradorPlataformaRepository administradores;
    private final PasswordEncoder passwordEncoder;
    private final EmisorSesion emisor;
    private final long minutosSesion;

    public SoporteService(AccesoSoporteRepository accesos,
                          RestauranteRepository restaurantes,
                          UsuarioRepository usuarios,
                          AdministradorPlataformaRepository administradores,
                          PasswordEncoder passwordEncoder,
                          EmisorSesion emisor,
                          @Value("${yuzu.soporte.minutos:60}") long minutosSesion) {
        this.accesos = accesos;
        this.restaurantes = restaurantes;
        this.usuarios = usuarios;
        this.administradores = administradores;
        this.passwordEncoder = passwordEncoder;
        this.emisor = emisor;
        this.minutosSesion = minutosSesion;
    }

    /** Desde la consola: un código para abrir la página de ese restaurante. */
    @Transactional
    public SoporteDto preparar(Long restauranteId) {
        Restaurante restaurante = restaurantes.findById(restauranteId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Restaurante no encontrado"));
        cuentaDeSoporte(restauranteId);

        String codigo = ReglasSoporte.nuevoCodigo();
        LocalDateTime ahora = Tiempo.ahora();
        AccesoSoporte acceso = new AccesoSoporte();
        acceso.setRestauranteId(restauranteId);
        acceso.setAdministradorId(SesionActual.usuarioId());
        acceso.setCodigoHash(ReglasSoporte.huella(codigo));
        acceso.setCreadoEn(ahora);
        acceso.setVenceEn(ahora.plusMinutes(ReglasSoporte.MINUTOS_CODIGO));
        accesos.save(acceso);
        return new SoporteDto(restaurante.getSubdominio(), codigo);
    }

    /** Desde la página del cliente: cambia el código por la sesión. */
    @Transactional
    public LoginResponse entrar(String codigo) {
        LocalDateTime ahora = Tiempo.ahora();
        AccesoSoporte acceso = accesos.findByCodigoHash(ReglasSoporte.huella(codigo))
                .filter(a -> ReglasSoporte.sirve(a.getVenceEn(), a.getEntradoEn(), ahora))
                .orElseThrow(SoporteService::codigoMalo);
        AdministradorPlataforma admin = administradores.findById(acceso.getAdministradorId())
                .filter(AdministradorPlataforma::isActivo)
                .orElseThrow(SoporteService::codigoMalo);
        if (accesos.marcarEntrada(acceso.getId(), ahora) != 1) {
            throw codigoMalo();
        }
        Restaurante restaurante = restaurantes.findById(acceso.getRestauranteId())
                .orElseThrow(SoporteService::codigoMalo);
        log.info("Soporte: {} entró al restaurante {} ({})", admin.getUsuario(), restaurante.getSubdominio(),
                restaurante.getId());
        return emisor.emitirSoporte(cuentaDeSoporte(restaurante.getId()), restaurante, admin.getId(),
                admin.getClaveVersion(), minutosSesion);
    }

    @Transactional(readOnly = true)
    public List<AccesoSoporteDto> historial() {
        List<AccesoSoporte> ultimos = accesos.findTop50ByEntradoEnIsNotNullOrderByEntradoEnDesc();
        Map<Long, Restaurante> porId = restaurantes
                .findAllById(ultimos.stream().map(AccesoSoporte::getRestauranteId).distinct().toList()).stream()
                .collect(Collectors.toMap(Restaurante::getId, Function.identity()));
        Map<Long, String> nombres = administradores.findAll().stream()
                .collect(Collectors.toMap(AdministradorPlataforma::getId, AdministradorPlataforma::getNombre));
        return ultimos.stream()
                .map(a -> new AccesoSoporteDto(a.getId(), porId.get(a.getRestauranteId()).getNombre(),
                        porId.get(a.getRestauranteId()).getSubdominio(),
                        nombres.getOrDefault(a.getAdministradorId(), ""), Tiempo.iso(a.getEntradoEn())))
                .toList();
    }

    /** La cuenta escondida de soporte de ese restaurante; se crea la primera vez. */
    private Usuario cuentaDeSoporte(Long restauranteId) {
        return usuarios.findByRestauranteIdAndSoporteTrue(restauranteId).orElseGet(() -> {
            Usuario cuenta = new Usuario();
            cuenta.setRestauranteId(restauranteId);
            cuenta.setUsuario(ReglasSoporte.USUARIO);
            cuenta.setNombre(ReglasSoporte.NOMBRE);
            cuenta.setRol("ADMIN");
            cuenta.setSoporte(true);
            // Una contraseña al azar que nadie conoce: igual, el login rechaza las cuentas de soporte.
            cuenta.setClaveHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            return usuarios.save(cuenta);
        });
    }

    private static ResponseStatusException codigoMalo() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Este enlace de soporte ya se usó o venció. Vuelve a la consola y toca «Entrar como soporte».");
    }
}
