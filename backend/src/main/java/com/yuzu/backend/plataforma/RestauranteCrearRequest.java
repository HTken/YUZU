package com.yuzu.backend.plataforma;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Un restaurante nuevo o, con {@code sucursalDe}, una sucursal nueva de otro (Mejora 12). El administrador es
 * obligatorio en un restaurante nuevo; en una sucursal es opcional (el dueño ya entra con su cuenta), pero si se
 * escribe hay que completar sus tres datos (lo revisa PlataformaService).
 */
public record RestauranteCrearRequest(
        @NotBlank(message = "El nombre del restaurante es obligatorio")
        @Size(max = 150, message = "El nombre no puede pasar de 150 caracteres")
        String nombre,

        @NotBlank(message = "El subdominio es obligatorio")
        @Size(max = 63, message = "El subdominio no puede pasar de 63 caracteres")
        String subdominio,

        @NotNull(message = "Elige un plan")
        Long planId,

        @NotNull(message = "Indica los días hasta el primer vencimiento")
        @Min(value = 0, message = "Los días no pueden ser negativos")
        @Max(value = 365, message = "Los días no pueden pasar de 365")
        Integer diasDePrueba,

        @Size(max = 60, message = "El usuario no puede pasar de 60 caracteres")
        @Pattern(regexp = "^[A-Za-z0-9._-]*$",
                 message = "El usuario solo puede tener letras, números, punto, guion y guion bajo")
        String adminUsuario,

        @Size(max = 150, message = "El nombre no puede pasar de 150 caracteres")
        String adminNombre,

        @Size(max = 64, message = "La contraseña no puede pasar de 64 caracteres")
        String adminClave,

        /** El restaurante del que es sucursal (si es la sucursal de una sucursal, se toma su principal). */
        Long sucursalDe,

        /** Copiar la carta de la principal (categorías, productos, fotos, insumos sin stock y recetas). */
        Boolean copiarCarta,

        /** Opcional: se guarda en los datos del negocio y sirve para buscar el restaurante en la consola. */
        @Size(max = 20, message = "El RUC tiene 11 números")
        String ruc,

        /** Opcional: el WhatsApp del dueño, para enviarle la constancia de pago. */
        @Size(max = 25, message = "El WhatsApp es demasiado largo")
        String whatsapp) {
}
