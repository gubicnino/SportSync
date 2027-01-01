package si.um.feri.sportsync.grpc;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.ClientCallStreamObserver;
import io.grpc.stub.ClientResponseObserver;
import si.um.feri.sportsync.grpc.proto.Dogodek;
import si.um.feri.sportsync.grpc.proto.DogodekZahtevek;
import si.um.feri.sportsync.grpc.proto.DogodkiZahtevek;
import si.um.feri.sportsync.grpc.proto.Ekipa;
import si.um.feri.sportsync.grpc.proto.EkipeZahtevek;
import si.um.feri.sportsync.grpc.proto.PretokZahtevek;
import si.um.feri.sportsync.grpc.proto.Sport;
import si.um.feri.sportsync.grpc.proto.SportSyncStoritevGrpc;
import si.um.feri.sportsync.grpc.proto.Spremljano;

/**
 * Most med brskalnikom in gRPC: brskalnik ne zna klicati gRPC neposredno, zato ta kontroler
 * vsak zahtevek prevede v gRPC klic prek nastavka (stub) in protobuf odgovor vrne kot JSON.
 * Tok {@code PretokDogodkov} posreduje naprej kot Server-Sent Events.
 */
@RestController
@RequestMapping("/api/grpc")
@ConditionalOnProperty(name = "grpc.enabled", havingValue = "true")
public class GrpcMostController {

	private static final long ROK_MS = 5000;

	private final SportSyncStoritevGrpc.SportSyncStoritevBlockingStub blokirajoc;
	private final SportSyncStoritevGrpc.SportSyncStoritevStub asinhron;

	public GrpcMostController(
			SportSyncStoritevGrpc.SportSyncStoritevBlockingStub blokirajoc,
			SportSyncStoritevGrpc.SportSyncStoritevStub asinhron) {
		this.blokirajoc = blokirajoc;
		this.asinhron = asinhron;
	}

	@GetMapping("/ekipe")
	public List<Map<String, Object>> ekipe(@RequestParam(required = false) String sport) {
		var odgovor = stub().seznamEkip(EkipeZahtevek.newBuilder().setSport(sport(sport)).build());
		return odgovor.getEkipeList().stream().map(GrpcMostController::json).toList();
	}

	@GetMapping("/dogodki")
	public Map<String, Object> dogodki(
			@RequestParam(required = false) String sport,
			@RequestParam(required = false, defaultValue = "") String ekipa,
			@RequestParam(required = false, defaultValue = "") String od,
			@RequestParam(name = "do", required = false, defaultValue = "") String doDatuma,
			@RequestParam(required = false, defaultValue = "") String status,
			@RequestParam(required = false, defaultValue = "") String iskanje,
			@RequestParam(required = false, defaultValue = "") List<String> celiSporti,
			@RequestParam(required = false, defaultValue = "") List<String> ekipe) {
		long zacetek = System.nanoTime();
		var odgovor = stub().isciDogodke(DogodkiZahtevek.newBuilder().setSport(sport(sport)).setEkipaId(ekipa)
				.setOdDatuma(od).setDoDatuma(doDatuma).setStatus(status).setIskanje(iskanje)
				.setSpremljano(spremljano(celiSporti, ekipe)).build());
		long trajanjeUs = (System.nanoTime() - zacetek) / 1000;
		return Map.of(
				"skupaj", odgovor.getSkupaj(),
				"velikostProtobufB", odgovor.getSerializedSize(),
				"trajanjeUs", trajanjeUs,
				"dogodki", odgovor.getDogodkiList().stream().map(GrpcMostController::json).toList());
	}

	@GetMapping("/dogodki/{id}")
	public Map<String, Object> dogodek(@PathVariable String id) {
		return json(stub().podrobnostiDogodka(DogodekZahtevek.newBuilder().setId(id).build()));
	}

	/** Vsak dogodek iz gRPC toka takoj poslje v brskalnik kot SSE dogodek {@code dogodek}. */
	@GetMapping(path = "/pretok", produces = "text/event-stream")
	public SseEmitter pretok(
			@RequestParam(required = false) String sport,
			@RequestParam(required = false, defaultValue = "") String ekipa,
			@RequestParam(required = false, defaultValue = "0") int zamikMs,
			@RequestParam(required = false, defaultValue = "") String od,
			@RequestParam(name = "do", required = false, defaultValue = "") String doDatuma,
			@RequestParam(required = false, defaultValue = "") String status,
			@RequestParam(required = false, defaultValue = "") String iskanje,
			@RequestParam(required = false, defaultValue = "") List<String> celiSporti,
			@RequestParam(required = false, defaultValue = "") List<String> ekipe) {
		PretokZahtevek zahtevek = PretokZahtevek.newBuilder()
				.setSport(sport(sport)).setEkipaId(ekipa).setZamikMs(zamikMs)
				.setOdDatuma(od).setDoDatuma(doDatuma).setStatus(status).setIskanje(iskanje)
				.setSpremljano(spremljano(celiSporti, ekipe)).build();
		SseEmitter emitter = new SseEmitter(0L);
		AtomicReference<ClientCallStreamObserver<PretokZahtevek>> klic = new AtomicReference<>();
		Runnable prekini = () -> {
			var k = klic.get();
			if (k != null) {
				k.cancel("Brskalnik je zaprl povezavo.", null);
			}
		};
		emitter.onCompletion(prekini);
		emitter.onTimeout(prekini);
		emitter.onError(napaka -> prekini.run());

		asinhron.pretokDogodkov(zahtevek, new ClientResponseObserver<PretokZahtevek, Dogodek>() {
			private int stevec;

			@Override
			public void beforeStart(ClientCallStreamObserver<PretokZahtevek> zahtevki) {
				klic.set(zahtevki);
			}

			@Override
			public void onNext(Dogodek dogodek) {
				try {
					emitter.send(SseEmitter.event().name("dogodek").id(String.valueOf(++stevec)).data(json(dogodek)));
				} catch (IOException e) {
					prekini.run();
				}
			}

			@Override
			public void onError(Throwable t) {
				if (Status.fromThrowable(t).getCode() == Status.Code.CANCELLED) {
					return;
				}
				try {
					emitter.send(SseEmitter.event().name("napaka").data(Map.of("napaka", opis(t))));
					emitter.complete();
				} catch (IOException | IllegalStateException e) {
					emitter.completeWithError(t);
				}
			}

			@Override
			public void onCompleted() {
				try {
					emitter.send(SseEmitter.event().name("konec").data(Map.of("skupaj", stevec)));
					emitter.complete();
				} catch (IOException | IllegalStateException e) {
					// brskalnik je ze odsel
				}
			}
		});
		return emitter;
	}

	@ExceptionHandler(StatusRuntimeException.class)
	ResponseEntity<Map<String, String>> grpcNapaka(StatusRuntimeException e) {
		HttpStatus status = switch (e.getStatus().getCode()) {
			case NOT_FOUND -> HttpStatus.NOT_FOUND;
			case INVALID_ARGUMENT -> HttpStatus.BAD_REQUEST;
			case UNAVAILABLE, DEADLINE_EXCEEDED -> HttpStatus.SERVICE_UNAVAILABLE;
			default -> HttpStatus.INTERNAL_SERVER_ERROR;
		};
		return ResponseEntity.status(status).body(Map.of("napaka", opis(e)));
	}

	@ExceptionHandler(IllegalArgumentException.class)
	ResponseEntity<Map<String, String>> neveljavenParameter(IllegalArgumentException e) {
		return ResponseEntity.badRequest().body(Map.of("napaka", e.getMessage()));
	}

	private SportSyncStoritevGrpc.SportSyncStoritevBlockingStub stub() {
		return blokirajoc.withDeadlineAfter(ROK_MS, TimeUnit.MILLISECONDS);
	}

	/** Prazno ali {@code null} = vsi sporti; sicer mora biti ime iz enuma (FOOTBALL, F1, BASKETBALL). */
	static Sport sport(String vrednost) {
		if (vrednost == null || vrednost.isBlank()) {
			return Sport.SPORT_NEDOLOCEN;
		}
		try {
			Sport s = Sport.valueOf(vrednost.trim().toUpperCase(Locale.ROOT));
			if (s != Sport.UNRECOGNIZED && s != Sport.SPORT_NEDOLOCEN) {
				return s;
			}
		} catch (IllegalArgumentException e) {
			// spodaj
		}
		throw new IllegalArgumentException("Neznan sport '" + vrednost + "'. Dovoljeno: FOOTBALL, F1, BASKETBALL.");
	}

	private static Spremljano spremljano(List<String> celiSporti, List<String> ekipe) {
		return Spremljano.newBuilder()
				.addAllCeliSporti(celiSporti.stream().map(GrpcMostController::sport).toList())
				.addAllEkipe(ekipe)
				.build();
	}

	private static String opis(Throwable t) {
		Status s = Status.fromThrowable(t);
		return s.getDescription() != null ? s.getDescription() : s.getCode().name();
	}

	private static Map<String, Object> json(Ekipa e) {
		return Map.of("id", e.getId(), "sport", e.getSport().name(), "ime", e.getIme(),
				"kratkoIme", e.getKratkoIme(), "tekmovanje", e.getTekmovanje(), "mesto", e.getMesto(), "grbUrl", e.getGrbUrl());
	}

	private static Map<String, Object> json(Dogodek d) {
		var m = new java.util.LinkedHashMap<String, Object>();
		m.put("id", d.getId());
		m.put("sport", d.getSport().name());
		m.put("tip", d.getTip());
		m.put("tekmovanje", d.getTekmovanje());
		m.put("naslov", d.getNaslov());
		m.put("datum", d.getDatum());
		m.put("ura", d.getUra());
		m.put("prizorisce", d.getPrizorisce());
		m.put("status", d.getStatus());
		m.put("rezultat", d.getRezultat());
		if (d.hasDomaci()) m.put("domaci", json(d.getDomaci()));
		if (d.hasGostje()) m.put("gostje", json(d.getGostje()));
		return m;
	}
}
