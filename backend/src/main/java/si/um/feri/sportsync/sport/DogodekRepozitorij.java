package si.um.feri.sportsync.sport;

import org.springframework.data.jpa.repository.JpaRepository;

import si.um.feri.sportsync.xmljson.model.Sport;

public interface DogodekRepozitorij extends JpaRepository<DogodekEntiteta, String> {

	boolean existsByTekmovanjeAndIdStartingWith(String tekmovanje, String predpona);

	boolean existsBySportAndIdStartingWith(Sport sport, String predpona);
}
