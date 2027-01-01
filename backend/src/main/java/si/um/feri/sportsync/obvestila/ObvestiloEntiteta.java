package si.um.feri.sportsync.obvestila;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "obvestila")
@Getter
@NoArgsConstructor
public class ObvestiloEntiteta {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	private Long uporabnikId;
	private Instant ustvarjeno;
	@Column(length = 1000)
	private String besedilo;

	public ObvestiloEntiteta(Long uporabnikId, String besedilo) {
		this.uporabnikId = uporabnikId;
		this.besedilo = besedilo;
		this.ustvarjeno = Instant.now();
	}
}
