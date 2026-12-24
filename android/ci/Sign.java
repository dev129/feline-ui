// Signs a CI-built APK with the permanent Feline UI key (APK Signature Scheme v2, minSdk 26).
// The key never lives in this repo: see android/ci/sign-release.sh.
import com.android.apksig.*;
import java.io.*; import java.security.*; import java.security.cert.*; import java.util.*;
public class Sign {
  public static void main(String[] a) throws Exception {
    char[] pw = new String(java.nio.file.Files.readAllBytes(new File(a[1]).toPath())).trim().toCharArray();
    KeyStore ks = KeyStore.getInstance("PKCS12"); try (FileInputStream f = new FileInputStream(a[0])) { ks.load(f, pw); }
    PrivateKey k = (PrivateKey) ks.getKey("feline", pw);
    X509Certificate c = (X509Certificate) ks.getCertificate("feline");
    ApkSigner.SignerConfig sc = new ApkSigner.SignerConfig.Builder("feline", k, Collections.singletonList(c)).build();
    new ApkSigner.Builder(Collections.singletonList(sc)).setInputApk(new File(a[2])).setOutputApk(new File(a[3]))
      .setMinSdkVersion(26).setV1SigningEnabled(false).setV2SigningEnabled(true).build().sign();
    ApkVerifier.Result r = new ApkVerifier.Builder(new File(a[3])).build().verify();
    System.out.println("verified=" + r.isVerified() + " v2=" + r.isVerifiedUsingV2Scheme());
    for (ApkVerifier.IssueWithParams e : r.getErrors()) System.out.println("ERROR " + e);
    byte[] d = MessageDigest.getInstance("SHA-256").digest(r.getSignerCertificates().get(0).getEncoded());
    StringBuilder h = new StringBuilder(); for (byte b : d) h.append(String.format("%02x", b));
    System.out.println("cert_sha256=" + h);
    if (!r.isVerified()) System.exit(1);
  }
}
