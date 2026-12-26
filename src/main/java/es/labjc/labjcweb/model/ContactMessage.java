package es.labjc.labjcweb.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
public class ContactMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String senderName; // Nombre de quien envía
    private String senderEmail; // Email de quien envía

    // TEXT admite unos 65.000 bytes, frente a los 255 caracteres del VARCHAR
    // por defecto, que hacía perder los mensajes largos.
    // OJO: con ddl-auto=update, Hibernate NO cambia una columna que ya existe:
    //   ALTER TABLE contact_message MODIFY message TEXT;
    @Column(name = "message", columnDefinition = "TEXT")
    private String message; // El mensaje

    private LocalDateTime sentAt; // Fecha de envío

    @Column(name = "is_read")
    private boolean read = false; // Para marcar si ya lo has leído o no

    @Column(length = 45)
    private String clientIp; // IP real del remitente (ver ClientIpResolver)

    // En bases de datos existentes:
    //   ALTER TABLE contact_message MODIFY user_agent VARCHAR(512);
    @Column(length = 512)
    private String userAgent; // Cabecera User-Agent del navegador/cliente que envió el formulario

    // Constructor útil
    public ContactMessage(String senderName, String senderEmail, String message) {
        this.senderName = senderName;
        this.senderEmail = senderEmail;
        this.message = message;
        this.sentAt = LocalDateTime.now();
    }
}