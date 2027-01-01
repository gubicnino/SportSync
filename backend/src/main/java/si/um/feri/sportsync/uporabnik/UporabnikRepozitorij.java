package si.um.feri.sportsync.uporabnik;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UporabnikRepozitorij extends JpaRepository<UporabnikEntiteta, Long> {

	Optional<UporabnikEntiteta> findFirstByImeIgnoreCase(String ime);

	Optional<UporabnikEntiteta> findByZeton(String zeton);
}
