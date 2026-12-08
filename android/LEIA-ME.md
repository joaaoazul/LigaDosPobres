# App Android (Play Store)

A app da Play Store é uma Trusted Web Activity: o site https://minhaquota.com
aberto no Chrome do telemóvel, sem barra de endereço, com ícone, ecrã inicial e
notificações push. Não há código Android para manter; o que muda no site muda
na app no mesmo instante.

Gerada com o [Bubblewrap](https://github.com/GoogleChromeLabs/bubblewrap) a
partir de `twa-manifest.json`, que é a única fonte: o projeto Gradle gerado não
vive no repositório.

## Onde está cada coisa nesta máquina

O caminho do utilizador tem um "ã", que parte as ferramentas de build do
Android. Por isso fica tudo em `C:\gh\quota-android`:

- `jdk\jdk-17...`: o JDK que o Bubblewrap pede
- `android_sdk\`: o SDK do Android (build-tools e plataforma 36)
- `chave\quota-upload.jks`: a chave de carregamento, **fora do repositório**;
  a password está em `chave\LEIA-ME-SEGREDO.txt`
- `twa\`: o projeto gerado

`~/.bubblewrap/config.json` aponta para o JDK e o SDK acima.

## Fazer uma versão nova

1. Subir `appVersionCode` (inteiro, +1 sempre) e `appVersionName` aqui.
2. Copiar para `C:\gh\quota-android\twa\` e lá dentro:
   `bubblewrap update --skipVersionUpgrade` e depois `bubblewrap build`, com
   `BUBBLEWRAP_KEYSTORE_PASSWORD`/`BUBBLEWRAP_KEY_PASSWORD`,
   `GRADLE_USER_HOME=C:\gh\quota-android\gradle-home` e a pasta `twa` no
   `PATH` (este Windows tem `NoDefaultCurrentDirectoryInExePath`, e sem isso o
   `gradlew.bat` não é encontrado).
3. O `jarsigner` não está no PATH, por isso o Bubblewrap pára depois do APK.
   Assinar o bundle à mão com o do JDK 17:
   `jarsigner -sigalg SHA256withRSA -digestalg SHA-256 -keystore
   C:/gh/quota-android/chave/quota-upload.jks -signedjar app-release-bundle.aab
   app/build/outputs/bundle/release/app-release.aab quota-upload`
4. Carregar `app-release-bundle.aab` na Play Console.

O Bubblewrap procura `tools\bin\sdkmanager.bat` dentro do SDK: `tools` é uma
ligação (junction) para `cmdline-tools\latest`. As licenças do SDK foram
aceites pelo João a 2026-12-08.

## A ligação site–app

O Chrome só tira a barra de endereço se o site declarar a app em
`/.well-known/assetlinks.json` (ver `AssetLinksController`). As impressões vão
na variável `ANDROID_SHA256` do servidor, separadas por vírgulas:

- a da chave de carregamento:
  `29:3C:BD:DA:9B:96:D1:5B:4E:34:56:27:48:A3:9C:82:C6:B5:BA:64:C1:EE:8C:90:80:7B:49:29:CE:97:57:CB`
- a do Play App Signing: Play Console, a app, Testar e lançar, Configuração,
  Integridade da app, Assinatura de apps, "Impressão digital do certificado
  SHA-256" da chave de assinatura de apps.

Sem a segunda, a app instalada pela Play Store abre com a barra de endereço.
