package si.um.feri.sportsync.grpc;

import java.util.UUID;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;

/**
 * Nakljucen kljuc, ki velja do zaustavitve. Pozna ga samo REST most v isti aplikaciji, zato drugi
 * programi na racunalniku prek gRPC ne morejo brati zasebnih dogodkov uporabnikov.
 */
class GrpcKljuc implements ServerInterceptor {

	private static final Metadata.Key<String> GLAVA = Metadata.Key.of("sportsync-kljuc", Metadata.ASCII_STRING_MARSHALLER);

	private final String kljuc = UUID.randomUUID().toString();

	Metadata glava() {
		Metadata m = new Metadata();
		m.put(GLAVA, kljuc);
		return m;
	}

	@Override
	public <Z, O> ServerCall.Listener<Z> interceptCall(ServerCall<Z, O> klic, Metadata glave, ServerCallHandler<Z, O> naprej) {
		if (kljuc.equals(glave.get(GLAVA))) {
			return naprej.startCall(klic, glave);
		}
		klic.close(Status.UNAUTHENTICATED.withDescription("Manjka kljuc aplikacije."), new Metadata());
		return new ServerCall.Listener<>() {
		};
	}
}
