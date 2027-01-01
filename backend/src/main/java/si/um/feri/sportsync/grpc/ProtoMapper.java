package si.um.feri.sportsync.grpc;

import si.um.feri.sportsync.grpc.proto.Dogodek;
import si.um.feri.sportsync.grpc.proto.Ekipa;
import si.um.feri.sportsync.grpc.proto.Sport;
import si.um.feri.sportsync.xmljson.povezava.PovezanDogodek;

/** Pretvorba Java zapisov iz nalog 1–2 v protobuf sporocila. Protobuf ne sprejme {@code null}. */
final class ProtoMapper {

	private ProtoMapper() {
	}

	static Sport sport(si.um.feri.sportsync.xmljson.model.Sport sport) {
		return sport == null ? Sport.SPORT_NEDOLOCEN : Sport.valueOf(sport.name());
	}

	static Ekipa ekipa(si.um.feri.sportsync.xmljson.model.Ekipa e) {
		Ekipa.Builder b = Ekipa.newBuilder().setId(e.id()).setSport(sport(e.sport()));
		if (e.ime() != null) b.setIme(e.ime());
		if (e.kratkoIme() != null) b.setKratkoIme(e.kratkoIme());
		if (e.tekmovanje() != null) b.setTekmovanje(e.tekmovanje());
		if (e.mesto() != null) b.setMesto(e.mesto());
		if (e.grbUrl() != null) b.setGrbUrl(e.grbUrl());
		if (e.ustanovljena() != null) b.setUstanovljena(e.ustanovljena());
		return b.build();
	}

	static Dogodek dogodek(PovezanDogodek d) {
		Dogodek.Builder b = Dogodek.newBuilder()
				.setId(d.id())
				.setSport(sport(d.sport()))
				.setRezultat(d.prikazRezultata());
		if (d.tip() != null) b.setTip(d.tip().name());
		if (d.tekmovanje() != null) b.setTekmovanje(d.tekmovanje());
		if (d.naslov() != null) b.setNaslov(d.naslov());
		if (d.datum() != null) b.setDatum(d.datum().toString());
		if (d.ura() != null) b.setUra(d.ura().toString());
		if (d.prizorisce() != null) b.setPrizorisce(d.prizorisce());
		if (d.status() != null) b.setStatus(d.status().name());
		if (d.domaci() != null) b.setDomaci(ekipa(d.domaci()));
		if (d.gostje() != null) b.setGostje(ekipa(d.gostje()));
		return b.build();
	}
}
