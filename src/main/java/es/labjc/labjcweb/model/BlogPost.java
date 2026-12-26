package es.labjc.labjcweb.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import java.time.LocalDateTime;
import lombok.Data; // Importante para @Data
import lombok.NoArgsConstructor;

@Data // <-- Lombok: Crea getters, setters, toString, etc. automáticamente
@NoArgsConstructor // <-- Lombok: Crea un constructor vacío (requerido por JPA)
@Entity // <-- JPA: Le dice a Spring que esto es una tabla de BBDD
public class BlogPost {

    @Id // <-- JPA: Marca esto como la Clave Primaria (ID único)
    @GeneratedValue(strategy = GenerationType.IDENTITY) // <-- JPA: Autoinmcremental
    private Long id;

    private String title; // Título del post

    // MEDIUMTEXT admite hasta 16 MB, frente a los 4000 caracteres del VARCHAR
    // anterior, que se quedaba corto para artículos largos con HTML.
    // OJO: con ddl-auto=update, Hibernate NO cambia el tipo de una columna
    // que ya existe; en bases de datos existentes hay que aplicar a mano:
    //   ALTER TABLE blog_post MODIFY content MEDIUMTEXT;
    @Column(name = "content", columnDefinition = "MEDIUMTEXT")
    private String content; // El contenido (HTML o Markdown) del post
    private LocalDateTime createdAt; // Fecha de creación

    // Constructor para crear posts fácilmente (Lombok se encarga del resto)
    public BlogPost(String title, String content) {
        this.title = title;
        this.content = content;
        this.createdAt = LocalDateTime.now();
    }

    // Extracto en texto plano para el listado del blog (no persistido: no crea columna)
    private static final int EXCERPT_LENGTH = 155;

    public String getExcerpt() {
        if (content == null) {
            return "";
        }
        String plainText = content.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        if (plainText.length() <= EXCERPT_LENGTH) {
            return plainText;
        }
        String cut = plainText.substring(0, EXCERPT_LENGTH);
        int lastSpace = cut.lastIndexOf(' ');
        if (lastSpace > EXCERPT_LENGTH / 2) {
            cut = cut.substring(0, lastSpace);
        }
        return cut.replaceAll("[,.;:!?]+$", "").trim() + "…";
    }

    // Tiempo estimado de lectura en minutos (no persistido: no crea columna)
    public int getReadingTimeMinutes() {
        if (content == null || content.isBlank()) {
            return 1;
        }
        String plainText = content.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        if (plainText.isEmpty()) {
            return 1;
        }
        int words = plainText.split("\\s+").length;
        return Math.max(1, (int) Math.ceil(words / 200.0));
    }
}