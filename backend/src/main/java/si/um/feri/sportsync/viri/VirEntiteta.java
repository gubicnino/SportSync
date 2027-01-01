package si.um.feri.sportsync.viri;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Stanje vira: zadnji uspeh, zadnji poskus in (kjer ni svoje tabele) zadnja vsebina kot JSON. */
@Entity
@Table(name = "viri")
@Getter
@Setter
@NoArgsConstructor
public class VirEntiteta {

	@Id
	@Enumerated(EnumType.STRING)
	private Vir id;
	private Instant osvezeno;
	private Instant poskus;
	@Column(length = 1000)
	private String napaka;
	private String opis;
	@Column(length = 10_000_000)
	private String vsebina;

	public VirEntiteta(Vir id) {
		this.id = id;
	}
}
