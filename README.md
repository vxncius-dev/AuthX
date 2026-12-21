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

> O app não envia dados do cofre para fora do dispositivo. O modelo de leitura de QR e as fontes Poppins e Cormorant Garamond estão incluídos no APK.

Consulte a [Política de Privacidade](app/src/main/assets/privacy.txt), os [Termos de Uso](app/src/main/assets/terms.txt) e os [Avisos de Terceiros](THIRD_PARTY_NOTICES.md).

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

* [GitHub Releases — v1.24.0](https://github.com/vxncius-dev/AuthX/releases/download/v1.24.0/authx-v1.24.0.apk)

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

## Passkeys no Android 14 ou superior

Passkeys funcionam em navegadores compatíveis; apps nativos ainda não são suportados.

Ative o AuthX como provedor em **Senhas, chaves de acesso e preenchimento automático** nas configurações do Android. Em um site HTTPS, escolha criar ou usar uma passkey, selecione o AuthX e confirme com biometria forte. O navegador precisa encaminhar a origem e o `clientDataHash` ao Credential Manager. O provedor usa ES256, atestado `none` e contador zero. O navegador autorizado valida o domínio do site. O AuthX restringe o RP ID ao host da origem ou a um domínio pai.

As chaves privadas ficam cifradas com AES-GCM usando uma chave do Android Keystore dentro do cofre SQLCipher. Faça um backup após cada cadastro. Exportações com passkeys usam `.authx` V4, com Argon2id e AES-GCM. Versões antigas do app não conseguem importar V4. Sem passkeys a exportação continua em V3. A restauração protege as chaves com o Keystore do aparelho de destino e ignora IDs existentes.

A credencial é elegível para backup desde a criação (BE=1). BS começa em 0 e passa a 1 após concluir uma exportação ou restaurar a credencial. O app não consegue detectar se uma cópia externa foi apagada.

### Atualizar navegadores autorizados

1. Consulte a [lista de aplicativos privilegiados do Google](https://www.gstatic.com/gpm-passkeys-privileged-apps/apps.json). Confirme que o pacote é um navegador confiável e confira o SHA-256 do certificado da distribuição oficial com `apksigner verify --print-certs navegador.apk`.
2. Edite [passkey_browsers.json](app/src/main/assets/passkey_browsers.json) mantendo apenas pacotes revisados e assinaturas de produção (`release`). Registre o SHA-256 em hexadecimal maiúsculo com dois-pontos. Revise rotações e remova assinaturas revogadas.
3. Rode `gradlew.bat :app:testDebugUnitTest`, revise o diff e versione o arquivo. A lista é distribuída no APK e consultada offline. Teste cadastro e login no navegador em Android 14 ou superior antes de publicar.

Para reportar uma vulnerabilidade, consulte [SECURITY.md](SECURITY.md).

As dependências de terceiros e suas respectivas licenças estão documentadas em [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES.md).
