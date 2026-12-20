# AuthX

AuthX é um cofre digital para Android focado em privacidade. Ele combina gerenciamento de senhas, armazenamento de dados sensíveis (cartões, endereços e notas) e autenticação em dois fatores (TOTP) em um único app, com uma interface limpa em Jetpack Compose.

**Sem nuvem. Sem conta. Sem rastreamento.** Todos os dados ficam exclusivamente no dispositivo, protegidos por criptografia forte. O AuthX funciona offline e não depende de servidor próprio ou serviço de nuvem para armazenar ou sincronizar seus dados.

## Funcionalidades

- **Cofre local criptografado** — logins, cartões, endereços, notas e segredos TOTP em um banco SQLCipher com desbloqueio por biometria ou credencial do Android
- **TOTP / 2FA** — códigos de autenticação em dois fatores com configuração por leitura de QR Code e suporte a SHA1, SHA256 e SHA512, além de dígitos e período configuráveis
- **Android Autofill** — preenchimento automático de credenciais, cartões e endereços diretamente pelo sistema
- **Gerador de senhas** — senhas fortes geradas no app e nas sugestões do Autofill
- **Backups `.authx`** — exportação e importação com criptografia portátil (senha + AES-256-GCM), além da importação de CSVs antigos
- **Biometria e tela segura** — desbloqueio por biometria ou credencial do Android e bloqueio de captura de tela
- **Interface minimalista** — design system próprio com escala de cinza e acentos âmbar/teal, tipografia Poppins e animação Lottie no splash

## Segurança

A arquitetura segue o princípio de *defesa em profundidade*:

1. **Banco local:** o Room usa SQLCipher (AES-256). A versão atual ainda usa uma passphrase fixa para compatibilidade com cofres existentes. O isolamento do Android protege o arquivo contra outros apps comuns.
2. **Backups `.authx`:** o formato V3 usa **Argon2id + AES-256-GCM**, com sal e IV aleatórios e cabeçalho autenticado. Backups V2 com PBKDF2-HMAC-SHA256 continuam importáveis. Ambos podem ser restaurados em outro aparelho com a senha escolhida na exportação.
3. **Legado V1:** backups antigos, cuja chave dependia do Android Keystore, ainda podem ser lidos para importação, mas não são mais gerados.
4. **Autenticação:** biometria + passphrase para desbloquear o cofre. `FLAG_SECURE` impede a captura de tela enquanto o app está protegido.

> O app não envia dados do cofre para fora do dispositivo. A leitura de QR usa o modelo local incluído no app. As fontes sob demanda podem ser obtidas pelo Google Play Services.

Os ícones dos itens do cofre são gerados no aparelho. Consulte a [Política de Privacidade](app/src/main/assets/politica_privacidade.html), os [Termos de Uso](app/src/main/assets/termos_uso.html) e os [Avisos de Terceiros](THIRD_PARTY_NOTICES.md).

## Stack

| Camada | Tecnologia |
|---|---|
| Linguagem | Kotlin 1.9.22 |
| UI | Jetpack Compose (BOM 2024.10.01) + Material 3 |
| Persistência | Room 2.7.2 + SQLCipher 4.10.0 |
| Criptografia | javax.crypto (AES-GCM e PBKDF2), Bouncy Castle (Argon2id) |
| TOTP | kotlin-onetimepassword 2.4.1 |
| QR Code | CameraX 1.4.2 + ML Kit Barcode Scanning 17.3.0 |
| Autofill | androidx.autofill |
| Animações | Lottie 6.6.2 |
| Preferências | DataStore 1.0.0 |
| Build | AGP 8.6.0, minSdk 24, target/compileSdk 35 |

## Estrutura do projeto

```text
app/src/main/java/com/vxncius/authx/
├── MainActivity.kt
├── data/
│   ├── AppDatabase.kt
│   ├── VaultDao.kt
│   └── VaultItem.kt
├── logic/
│   ├── AuthxFileCrypto.kt
│   ├── CsvHandler.kt
│   ├── ImportValidator.kt
│   ├── TotpManager.kt
│   └── BiometricHelper.kt
├── service/
│   └── MyAutofillService.kt
└── ui/
    ├── HomeScreen.kt
    ├── SettingsScreen.kt
    ├── SplashScreen.kt
    ├── AddItemScreen.kt
    ├── AddCardScreen.kt
    ├── AddAddressScreen.kt
    ├── ItemDetailScreen.kt
    ├── PasswordGeneratorScreen.kt
    └── theme/

app/src/test/
```

A lógica de criptografia e importação (`logic/`) é **pura JVM** e coberta por testes unitários (`app/src/test`), mantendo o núcleo sensível independente do Android e verificável em CI.

## Instalação

A versão publicada do AuthX está disponível no GitHub Releases:

* [GitHub Releases — v1.22.0](https://github.com/vxncius-dev/AuthX/releases/download/v1.22.0/app-release.apk)

### Build local

```bash
git clone https://github.com/vxncius-dev/AuthX.git
cd AuthX
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

Para builds de release, as credenciais de assinatura são lidas de `local.properties` (ignorado pelo Git) ou de variáveis de ambiente:

```text
AUTHX_RELEASE_STORE_FILE
AUTHX_RELEASE_STORE_PASSWORD
AUTHX_RELEASE_KEY_ALIAS
AUTHX_RELEASE_KEY_PASSWORD
```

## Licença

O AuthX é **source-available, não comercial**. O código-fonte está disponível para consulta, estudo e contribuição. O uso comercial exige autorização prévia. Consulte [LICENSE](LICENSE).

## Modelo de ameaças

O AuthX depende do isolamento entre apps do Android. Um aparelho comprometido ou alguém com acesso ao processo do app pode ler dados do cofre. A passphrase fixa também limita a proteção se alguém copiar o banco local. Backups portáteis dependem da força da senha escolhida. Apps autorizados a ler a área de transferência podem acessar um valor copiado enquanto ele estiver disponível.

O app oferece Autofill. Para oferecer passkeys ainda precisa de um `CredentialProviderService` separado, com declaração de credenciais de senha e chave pública, verificação de chamadores, operações WebAuthn/ES256 vinculadas ao `clientDataHash`, proteção de chaves privadas e autenticação na criação e no uso. Os indicadores BE/BS devem refletir a política de backup das credenciais.

Para reportar uma vulnerabilidade, consulte [SECURITY.md](SECURITY.md).

As dependências de terceiros e suas respectivas licenças estão documentadas em [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES.md).
