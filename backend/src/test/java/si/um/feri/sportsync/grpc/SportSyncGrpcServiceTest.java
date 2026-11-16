package si.um.feri.sportsync.grpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import si.um.feri.sportsync.grpc.proto.Dogodek;
import si.um.feri.sportsync.grpc.proto.DogodekZahtevek;
import si.um.feri.sportsync.grpc.proto.DogodkiZahtevek;
import si.um.feri.sportsync.grpc.proto.EkipeZahtevek;
import si.um.feri.sportsync.grpc.proto.PretokZahtevek;
import si.um.feri.sportsync.grpc.proto.Sport;
import si.um.feri.sportsync.grpc.proto.SportSyncStoritevGrpc;
import si.um.feri.sportsync.xmljson.DataLinker;
import si.um.feri.sportsync.xmljson.XmlLoader;

/** Vsi 4 RPC klici prek pravega gRPC kanala (in-process, brez omreznega porta) nad data/*.xml. */
class SportSyncGrpcServiceTest {

	private Server server;
	private ManagedChannel kanal;
	private SportSyncStoritevGrpc.SportSyncStoritevBlockingStub stub;

	@BeforeEach
	void zazeni() throws Exception {
		var podatki = new DataLinker().povezi(new XmlLoader().nalozi(Path.of("data")));
		String ime = InProcessServerBuilder.generateName();
		server = InProcessServerBuilder.forName(ime).directExecutor()
				.addService(new SportSyncGrpcService(podatki)).build().start();
		kanal = InProcessChannelBuilder.forName(ime).directExecutor().build();
		stub = SportSyncStoritevGrpc.newBlockingStub(kanal);
	}

	@AfterEach
	void ustavi() {
		kanal.shutdownNow();
		server.shutdownNow();
	}

	@Test
	void seznamEkipFiltriraPoSportu() {
		var vse = stub.seznamEkip(EkipeZahtevek.getDefaultInstance()).getEkipeList();
		var nogomet = stub.seznamEkip(EkipeZahtevek.newBuilder().setSport(Sport.FOOTBALL).build()).getEkipeList();
		assertEquals(14, vse.size());
		assertFalse(nogomet.isEmpty());
		assertTrue(nogomet.size() < vse.size());
		assertTrue(nogomet.stream().allMatch(e -> e.getSport() == Sport.FOOTBALL));
	}

	@Test
	void isciDogodkeVrneDogodkeEkipe() {
		var odgovor = stub.isciDogodke(DogodkiZahtevek.newBuilder().setEkipaId("fd:57").build());
		assertTrue(odgovor.getSkupaj() > 0);
		assertEquals(odgovor.getSkupaj(), odgovor.getDogodkiCount());
		assertTrue(odgovor.getDogodkiList().stream()
				.allMatch(d -> d.getDomaci().getId().equals("fd:57") || d.getGostje().getId().equals("fd:57")));
	}

	@Test
	void podrobnostiDogodka() {
		Dogodek d = stub.podrobnostiDogodka(DogodekZahtevek.newBuilder().setId("fd:537812").build());
		assertEquals("Arsenal", d.getDomaci().getIme());
		assertEquals("2 : 1", d.getRezultat());
		assertEquals("2026-10-18", d.getDatum());
	}

	@Test
	void neznanDogodekVrneNotFound() {
		var napaka = assertThrows(StatusRuntimeException.class,
				() -> stub.podrobnostiDogodka(DogodekZahtevek.newBuilder().setId("ne-obstaja").build()));
		assertEquals(Status.Code.NOT_FOUND, napaka.getStatus().getCode());
	}

	@Test
	void pretokVrneVseDogodkeSportaPoVrsti() {
		List<Dogodek> prejeti = new ArrayList<>();
		stub.pretokDogodkov(PretokZahtevek.newBuilder().setSport(Sport.F1).setZamikMs(1).build())
				.forEachRemaining(prejeti::add);
		int vsiF1 = stub.isciDogodke(DogodkiZahtevek.newBuilder().setSport(Sport.F1).build()).getSkupaj();
		assertEquals(vsiF1, prejeti.size());
		assertFalse(prejeti.isEmpty());
		for (int i = 1; i < prejeti.size(); i++) {
			assertTrue(prejeti.get(i - 1).getDatum().compareTo(prejeti.get(i).getDatum()) <= 0);
		}
	}
}
