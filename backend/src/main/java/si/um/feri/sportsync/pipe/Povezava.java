package si.um.feri.sportsync.pipe;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.file.Path;

/**
 * Odprta povezava na poimenovano cev. .NET ({@code NamedPipeServerStream}) cev v Windows izpostavi
 * kot {@code \\.\pipe\<ime>}, ki jo Java odpre kot navadno datoteko; v Linux/macOS pa je ista cev
 * Unix domain socket {@code /tmp/CoreFxPipe_<ime>}.
 */
interface Povezava extends Closeable {

	InputStream vhod();

	OutputStream izhod();

	/** Odpre novo povezavo; vrze {@link IOException}, ce streznik ne poslusa ali so vse instance zasedene. */
	@FunctionalInterface
	interface Odpiralec {
		Povezava odpri() throws IOException;
	}

	static Odpiralec zaCev(String ime) {
		boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
		return windows ? () -> windows(ime) : () -> unix(ime);
	}

	static String opisCevi(String ime) {
		boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
		return windows ? "\\\\.\\pipe\\" + ime : "/tmp/CoreFxPipe_" + ime;
	}

	private static Povezava windows(String ime) throws IOException {
		RandomAccessFile cev = new RandomAccessFile(opisCevi(ime), "rw");
		InputStream vhod = new InputStream() {
			@Override
			public int read() throws IOException {
				return cev.read();
			}

			@Override
			public int read(byte[] b, int off, int len) throws IOException {
				return cev.read(b, off, len);
			}
		};
		OutputStream izhod = new OutputStream() {
			@Override
			public void write(int b) throws IOException {
				cev.write(b);
			}

			@Override
			public void write(byte[] b, int off, int len) throws IOException {
				cev.write(b, off, len);
			}
		};
		return new Povezava() {
			public InputStream vhod() { return vhod; }
			public OutputStream izhod() { return izhod; }
			public void close() throws IOException { cev.close(); }
		};
	}

	private static Povezava unix(String ime) throws IOException {
		SocketChannel kanal = SocketChannel.open(StandardProtocolFamily.UNIX);
		try {
			kanal.connect(UnixDomainSocketAddress.of(Path.of(opisCevi(ime))));
		} catch (IOException e) {
			kanal.close();
			throw e;
		}
		InputStream vhod = Channels.newInputStream(kanal);
		OutputStream izhod = Channels.newOutputStream(kanal);
		return new Povezava() {
			public InputStream vhod() { return vhod; }
			public OutputStream izhod() { return izhod; }
			public void close() throws IOException { kanal.close(); }
		};
	}
}
