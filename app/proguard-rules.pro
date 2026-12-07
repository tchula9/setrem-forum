# Modelos lidos/escritos no Firestore por mapas — nada a manter por reflexão.
# Mantém nomes de linha nos relatórios de falha.
-keepattributes SourceFile,LineNumberTable

# Remove logs de depuração do release (exceções do Firestore incluem caminhos com uid).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
