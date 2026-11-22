public class HashGen {
  public static void main(String[] a) throws Exception {
    com.reuseloop.util.PasswordHasher h = new com.reuseloop.util.PasswordHasher(10_000);
    for (String p : a) System.out.println(p + "=" + h.hash(p));
  }
}
