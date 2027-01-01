package si.um.feri.sportsync.grpc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.grpc.Grpc;
import io.grpc.InsecureChannelCredentials;
import io.grpc.InsecureServerCredentials;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.stub.MetadataUtils;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import si.um.feri.sportsync.grpc.proto.SportSyncStoritevGrpc;
import si.um.feri.sportsync.sport.SkupniPodatki;
import si.um.feri.sportsync.xmljson.DataLinker;
import si.um.feri.sportsync.xmljson.XmlLoader;

/**
 * Naloga 5 (gRPC): ob zagonu zazene gRPC streznik na {@code grpc.port} in ustvari kanal ter
 * nastavka (stub), prek katerih REST most {@link GrpcMostController} klice streznik. Vklopi se s
 * profilom {@code grpc} (glej {@code application-grpc.properties}).
 */
@Configuration
@ConditionalOnProperty(name = "grpc.enabled", havingValue = "true")
public class GrpcConfig {

	private final GrpcKljuc kljuc = new GrpcKljuc();

	@Bean(destroyMethod = "")
	Server grpcServer(
			@Value("${grpc.port:9090}") int port,
			@Value("${xmljson.data-dir:data}") String mapaPodatkov,
			ObjectProvider<SkupniPodatki> baza) {
		// profil "web": podatki iz baze; sicer (naloga 5) izmisljeni podatki iz XML
		SkupniPodatki izBaze = baza.getIfAvailable();
		SportSyncGrpcService storitev;
		if (izBaze != null) {
			storitev = new SportSyncGrpcService(izBaze::vsi);
		} else {
			storitev = new SportSyncGrpcService(new DataLinker().povezi(new XmlLoader().nalozi(Path.of(mapaPodatkov))));
		}
		try {
			var streznik = NettyServerBuilder
					// edini odjemalec je REST most v isti aplikaciji, zato port ni odprt v omrezje
					.forAddress(new InetSocketAddress(InetAddress.getLoopbackAddress(), port),
							InsecureServerCredentials.create())
					.addService(storitev);
			if (izBaze != null) {
				streznik.intercept(kljuc); // v bazi so tudi zasebni dogodki
			}
			return streznik.build().start();
		} catch (IOException e) {
			throw new UncheckedIOException("gRPC streznika ni bilo mogoce zagnati na portu " + port
					+ " (je port zaseden, npr. ze tece druga instanca? Spremeni z --grpc.port=...)", e);
		}
	}

	@Bean(destroyMethod = "")
	ManagedChannel grpcKanal(Server grpcServer, @Value("${grpc.target:localhost}") String gostitelj) {
		return Grpc.newChannelBuilderForAddress(gostitelj, grpcServer.getPort(), InsecureChannelCredentials.create())
				.build();
	}

	@Bean
	SportSyncStoritevGrpc.SportSyncStoritevBlockingStub grpcBlockingStub(ManagedChannel grpcKanal) {
		return SportSyncStoritevGrpc.newBlockingStub(grpcKanal)
				.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(kljuc.glava()));
	}

	@Bean
	SportSyncStoritevGrpc.SportSyncStoritevStub grpcAsyncStub(ManagedChannel grpcKanal) {
		return SportSyncStoritevGrpc.newStub(grpcKanal)
				.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(kljuc.glava()));
	}

	/** Ob zaustavitvi najprej zapre kanal, nato streznik. */
	@Bean
	AutoCloseable grpcZaustavitev(Server grpcServer, ManagedChannel grpcKanal) {
		return () -> {
			grpcKanal.shutdown().awaitTermination(2, TimeUnit.SECONDS);
			grpcServer.shutdown().awaitTermination(2, TimeUnit.SECONDS);
		};
	}
}
