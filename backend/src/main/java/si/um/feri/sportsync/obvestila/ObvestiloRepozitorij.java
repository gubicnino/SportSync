package si.um.feri.sportsync.obvestila;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ObvestiloRepozitorij extends JpaRepository<ObvestiloEntiteta, Long> {

	List<ObvestiloEntiteta> findByUporabnikIdOrderByIdDesc(Long uporabnikId);
}
