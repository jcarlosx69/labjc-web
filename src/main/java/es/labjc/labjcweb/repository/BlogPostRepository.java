package es.labjc.labjcweb.repository;

import es.labjc.labjcweb.model.BlogPost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository // Buena práctica, aunque no estrictamente necesario
public interface BlogPostRepository extends JpaRepository<BlogPost, Long> {
    // JpaRepository<TipoDeEntidad, TipoDelId>

    // Listado completo ordenado del artículo más reciente al más antiguo
    List<BlogPost> findAllByOrderByCreatedAtDesc();

    // Últimas 3 entradas para mostrar en la portada
    List<BlogPost> findTop3ByOrderByCreatedAtDesc();
}