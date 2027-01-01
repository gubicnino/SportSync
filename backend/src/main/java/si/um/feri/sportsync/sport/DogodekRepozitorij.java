package si.um.feri.sportsync.sport;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import si.um.feri.sportsync.xmljson.model.Sport;

public interface DogodekRepozitorij extends JpaRepository<DogodekEntiteta, String> {

	List<DogodekEntiteta> findByIdStartingWith(String predpona);

	boolean existsByTekmovanjeAndIdStartingWith(String tekmovanje, String predpona);

	boolean existsBySportAndIdStartingWith(Sport sport, String predpona);
}
