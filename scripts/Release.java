import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import com.android.apksig.KeyConfig;
import com.android.apksig.SigningCertificateLineage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.PEMDecoder;
import java.security.PEMEncoder;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.List;

class Release {
	record Signer(String name, KeyConfig key, X509Certificate cert) {
		ApkSigner.SignerConfig config(boolean hybrid) throws Exception {
			var builder = new ApkSigner.SignerConfig.Builder(name, key, List.of(cert));
			if (hybrid) {
				// Both signers start with an empty rotation history.
				var signer = new SigningCertificateLineage.SignerConfig.Builder(key, cert).build();
				var lineage = new SigningCertificateLineage.Builder(signer).build();
				builder.setLineageForMinSdkVersion(lineage, 37);
			}
			return builder.build();
		}
	}

	static X509Certificate certificate(Path dir, String name) throws Exception {
		try (var in = Files.newInputStream(dir.resolve(name + ".pem"))) {
			return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
		}
	}

	static Signer load(Path dir, String name) throws Exception {
		var cert = certificate(dir, name);
		cert.checkValidity();
		String pem = Files.readString(dir.resolve(name + ".key.pem"));
		var decoder = PEMDecoder.of();
		char[] password = null;
		try {
			if (pem.startsWith("-----BEGIN ENCRYPTED PRIVATE KEY-----")) {
				password = password(name);
				decoder = decoder.withDecryption(password);
			}
			var key = decoder.decode(pem, PrivateKey.class);
			return new Signer(name, new KeyConfig.Jca(key), cert);
		} finally {
			if (password != null)
				Arrays.fill(password, '\0');
		}
	}

	static char[] password(String prompt) {
		var console = System.console();
		if (console == null)
			throw new IllegalStateException("An interactive terminal is required for encrypted keys");
		char[] value = console.readPassword("%s password: ", prompt);
		if (value == null || value.length == 0)
			throw new IllegalArgumentException("A nonempty password is required");
		return value;
	}

	static void sign(Path dir, Path input, Path output) throws Exception {
		var ec = load(dir, "ecdsa-p384");
		var pq = load(dir, "ml-dsa-65");
		var hybrid = new ApkSigner.HybridSignerConfig.Builder()
			.setClassicalSignerConfig(ec.config(true))
			.setPqcSignerConfig(pq.config(true))
			.setMinSdkVersion(37)
			.build();

		new ApkSigner.Builder(List.of(ec.config(false)))
			.setInputApk(input.toFile())
			.setOutputApk(output.toFile())
			.setV4SigningEnabled(false)
			.setHybridSignerConfig(hybrid)
			.build().sign();
	}

	static void unpack(Path dir, Path store, boolean encrypt) throws Exception {
		char[] temporary = Files.readString(store.resolve("password")).strip().toCharArray();
		for (String name : List.of("ecdsa-p384", "ml-dsa-65")) {
			var ks = KeyStore.getInstance(store.resolve(name + ".p12").toFile(), temporary);
			var key = (PrivateKey) ks.getKey(name, temporary);
			var encoder = PEMEncoder.of();
			if (encrypt) {
				char[] pass = password(name);
				char[] repeat = password("Confirm " + name);
				try {
					if (!Arrays.equals(pass, repeat))
						throw new IllegalArgumentException("Passwords do not match");
					encoder = encoder.withEncryption(pass);
				} finally {
					Arrays.fill(pass, '\0');
					Arrays.fill(repeat, '\0');
				}
			}
			Files.writeString(store.resolve(name + ".key.pem"), encoder.encodeToString(key),
				StandardOpenOption.CREATE_NEW);
			Files.writeString(store.resolve(name + ".pem"),
				PEMEncoder.of().encodeToString((X509Certificate) ks.getCertificate(name)), StandardOpenOption.CREATE_NEW);
		}
		Files.createDirectory(dir);
		for (String name : List.of("ecdsa-p384", "ml-dsa-65")) {
			for (String suffix : List.of(".pem", ".key.pem"))
				Files.move(store.resolve(name + suffix), dir.resolve(name + suffix));
		}
	}

	static void verify(Path dir, Path apk) throws Exception {
		var result = new ApkVerifier.Builder(apk.toFile()).build().verify();
		if (!result.isVerified() || !result.isVerifiedUsingV3Scheme()
				|| !result.isVerifiedUsingV32Scheme())
			throw new SecurityException("Expected valid v3 and v3.2 signatures: " + result.getErrors());

		var hybrid = result.getV32SchemeSigner();
		var ec = certificate(dir, "ecdsa-p384");
		var pq = certificate(dir, "ml-dsa-65");
		if (!ec.equals(result.getV3SchemeSigners().getFirst().getCertificate())
				|| !ec.equals(hybrid.getClassicalSignerInfo().getCertificate())
				|| !pq.equals(hybrid.getPqcSignerInfo().getCertificate()))
			throw new SecurityException("Unexpected signing certificate");

		System.out.println("Verified v3 and v3.2 signatures against both release certificates");
	}

	public static void main(String[] args) throws Exception {
		Path dir = Path.of(args[0]);
		if (args.length >= 3 && args[1].equals("unpack")) {
			unpack(dir, Path.of(args[2]), args.length == 3);
			return;
		}
		if (args.length == 3 && args[1].equals("verify")) {
			verify(dir, Path.of(args[2]));
			return;
		}
		if (args.length != 4 || !args[1].equals("sign"))
			throw new IllegalArgumentException("Expected sign INPUT OUTPUT or verify APK");

		Path output = Path.of(args[3]).toAbsolutePath();
		if (!args[3].endsWith(".apk") || Files.exists(output))
			throw new IllegalArgumentException("Choose a new .apk output path");
		Path temp = Files.createTempFile(output.getParent(), "release-", ".apk");
		try {
			sign(dir, Path.of(args[2]), temp);
			verify(dir, temp);
			Files.move(temp, output);
		} finally {
			Files.deleteIfExists(temp);
		}
	}
}
