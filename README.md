# TP 14 : Client SOAP Android (Kotlin) avec ksoap2

Application Android **SOAPCompteApp** (Kotlin) qui consomme le service SOAP **BanqueWS** du TP13 (Spring Boot + Apache CXF) avec la bibliothèque **ksoap2-android**.
Elle permet de :

* **lister** les comptes bancaires (`getComptes`) ;
* **créer** un compte (`createCompte`) ;
* **supprimer** un compte (`deleteCompte`).

---

## 1. Architecture

```
┌──────────────────────────────┐   SOAP 1.1 / HTTP (XML)    ┌──────────────────────────────────┐
│  Émulateur Android           │ ─────────────────────────▶ │  TP13 – Spring Boot + CXF        │
│  SOAPCompteApp (Kotlin)      │                            │  http://localhost:8082/services/ws│
│  MainActivity                │ ◀───────────────────────── │  BanqueWS (JAX-WS)               │
│   └─ Service (ksoap2)        │      réponse XML           │   └─ CompteRepository (H2)       │
│   └─ CompteAdapter (Recycler)│                            └──────────────────────────────────┘
└──────────────────────────────┘
   URL vue depuis l'émulateur : http://10.0.2.2:8082/services/ws
```

> **10.0.2.2** est l'alias, à l'intérieur de l'émulateur Android, du `localhost` de la machine hôte.
> `localhost` dans l'émulateur désigne l'émulateur lui-même.

## 2. Structure du projet

```
tp14/
├── settings.gradle.kts            # dépôts : google, mavenCentral + dépôt Sonatype ksoap2
├── build.gradle.kts               # AGP 8.13.1 + Kotlin 2.4.0
├── gradle/wrapper/gradle-wrapper.properties  (Gradle 9.3.1)
└── app/
    ├── build.gradle.kts           # dépendances (material, recyclerview, coroutines, ksoap2)
    └── src/main/
        ├── AndroidManifest.xml    # permission INTERNET + usesCleartextTraffic
        ├── java/ma/projet/soapclient/
        │   ├── MainActivity.kt          # écran principal + coroutines
        │   ├── beans/Compte.kt          # data class
        │   ├── beans/TypeCompte.kt      # enum COURANT / EPARGNE
        │   ├── ws/Service.kt            # appels SOAP avec ksoap2
        │   └── adapter/CompteAdapter.kt # RecyclerView.Adapter + ViewHolder
        └── res/layout/
            ├── activity_main.xml  # RecyclerView + bouton Ajouter
            ├── item.xml           # une carte de compte (Chip, boutons Modifier/Supprimer)
            └── popup.xml          # formulaire « Nouveau compte » (solde + RadioGroup type)
```

## 3. Étapes réalisées

### Étape 1 – Création du projet
Projet Android « Empty Activity », nom **SOAPCompteApp**, package **`ma.projet.soapclient`**, langage **Kotlin**.
Le `minSdk` est passé à **24** (le TP indique 21), car les versions récentes d'AndroidX demandent au minimum l'API 23.

### Étape 2 – Dépendances
```kotlin
implementation("com.google.android.material:material:1.12.0")
implementation("androidx.recyclerview:recyclerview:1.4.0")
implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")   // lifecycleScope
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
implementation("com.google.code.ksoap2-android:ksoap2-android:3.6.4")
```
**ksoap2-android n'est pas sur Maven Central.** Il faut ajouter son dépôt dans `settings.gradle.kts` :
```kotlin
maven { url = uri("https://oss.sonatype.org/content/repositories/ksoap2-android-releases/") }
```

Le **Manifest** contient deux réglages obligatoires :
```xml
<uses-permission android:name="android.permission.INTERNET" />
<application android:usesCleartextTraffic="true" ...>
```
Le premier autorise l'accès réseau. Le second est nécessaire parce que, depuis Android 9, le trafic HTTP non chiffré est bloqué par défaut.

### Étape 3 – Modèle : `Compte` et `TypeCompte`
`data class Compte(id: Long?, solde: Double, dateCreation: Date, type: TypeCompte)` et `enum class TypeCompte { COURANT, EPARGNE }`.
La `data class` génère automatiquement `equals`, `hashCode`, `toString` et `copy`. `equals` est utile pour `adapter.removeCompte(compte)`, qui retrouve le compte avec `indexOf`.

### Étape 4 – Service SOAP (`ws/Service.kt`)
Le schéma est le même pour chaque appel :
```kotlin
val request  = SoapObject(NAMESPACE, "getComptes")              // 1. requête : namespace + opération
request.addProperty("id", id)                                   //    paramètres éventuels
val envelope = SoapSerializationEnvelope(SoapEnvelope.VER11)    // 2. enveloppe SOAP 1.1
envelope.dotNet = false                                         //    service Java, pas .NET
envelope.setOutputSoapObject(request)
HttpTransportSE(URL).call("", envelope)                         // 3. POST HTTP
val response = envelope.bodyIn as SoapObject                    // 4. lecture de la réponse
```

**Corrections apportées au code du TP** pour qu'il fonctionne avec le service du TP13 :

| Problème dans le code du TP | Correction |
|---|---|
| `NAMESPACE = "http://ws.soapAcount/"` (pas celui de notre service) | `http://ws.demo.example.com/`, le `targetNamespace` du WSDL TP13 (package `com.example.demo.ws` inversé) |
| `addProperty("solde", 1000.0)` → `RuntimeException: Cannot serialize` (ksoap2 ne sait pas sérialiser un `Double`) | `MarshalFloat().register(envelope)` |
| `envelope.response as Boolean` → `ClassCastException` (la réponse est un `SoapPrimitive`), donc « Erreur lors de la suppression » alors que le compte est bien supprimé | `envelope.response.toString().toBoolean()` |
| `xsi:type` ajoutés sur les paramètres | `envelope.implicitTypes = true` |
| `getComptes` avale l'exception, donc on affiche « Aucun compte » même si le serveur est éteint | l'exception est relancée et affichée dans un Toast « Erreur: … » |

### Étape 5 – `CompteAdapter` (RecyclerView)
* `onCreateViewHolder` « gonfle » (`inflate`) `item.xml` ;
* `onBindViewHolder` remplit la ligne avec un `Compte` ;
* `getItemCount` renvoie la taille de la liste.

Le **ViewHolder** garde les références (`findViewById` une seule fois) et les vues sont **recyclées** quand on fait défiler la liste.
`updateComptes` appelle `notifyDataSetChanged()`. `removeCompte` appelle `notifyItemRemoved(position)`, ce qui donne une animation de suppression.
Les clics remontent à l'activité par des lambdas `onEditClick` / `onDeleteClick`.

### Étape 6 – Interface
* `activity_main.xml` : un `RecyclerView` et un bouton « Ajouter », dans un `ConstraintLayout`.
* `item.xml` : n° de compte, solde (vert), `Chip` pour le type, date, boutons **Modifier** et **Supprimer** (rouge).
* `popup.xml` : `TextInputLayout`/`TextInputEditText` (`numberDecimal`) pour le solde, `RadioGroup` COURANT/EPARGNE.

Le thème hérite de `Theme.MaterialComponents…`. C'est obligatoire pour utiliser `Chip`, `MaterialButton` et `MaterialAlertDialogBuilder`.

### Étape 7 – `MainActivity`
* `initViews()`, `setupRecyclerView()`, `setupListeners()`, puis `loadComptes()` au démarrage.
* **Chaque appel SOAP est lancé avec `lifecycleScope.launch(Dispatchers.IO)`.** Un appel réseau sur le thread UI provoque une `NetworkOnMainThreadException`.
* Le retour à l'interface se fait avec `withContext(Dispatchers.Main)`, pour afficher un Toast ou mettre à jour l'adapter.
* La suppression passe par une confirmation `MaterialAlertDialogBuilder`. L'ajout passe par une boîte de dialogue construite à partir de `popup.xml`.
* **Modifier** affiche le détail du compte, car le service TP13 n'expose pas d'opération `updateCompte`.

## 4. Lancer le TP

1. Démarrer le **service TP13** : `DemoApplication` (port 8082). Le WSDL est sur http://localhost:8082/services/ws?wsdl, et 3 comptes sont insérés au démarrage.
2. Ouvrir `tp14` dans **Android Studio** et attendre le *Gradle Sync*.
3. Démarrer l'émulateur (*Device Manager* → ▶), puis **Run 'app'**.

## 5. Captures d'écran

### 5.1 Projet Android – Gradle BUILD SUCCESSFUL
Le projet est synchronisé. ksoap2 3.6.4 et kxml sont téléchargés depuis le dépôt Sonatype, et l'APK debug est compilé. On voit `Service.kt` avec le namespace `http://ws.demo.example.com/` et l'URL `http://10.0.2.2:8082/services/ws`.

![Build](screenshots/01-build.jpg)

### 5.2 Service SOAP TP13 démarré (port 8082)
`DemoApplication` (Spring Boot + CXF) écoute sur le port 8082 et insère 3 comptes au démarrage : `1 - COURANT - 5000.0`, `2 - EPARGNE - 12000.0`, `3 - COURANT - 750.5`.

![Service TP13](screenshots/02-service-tp13.jpg)

### 5.3 Application sur l'émulateur
Lancer l'émulateur (*Device Manager* → ▶), puis **Run 'app'**.

* Au démarrage, la liste affiche les 3 comptes (`getComptes`).
* **Ajouter** ouvre la boîte « Nouveau compte ». Après validation, le Toast « Compte ajouté. » s'affiche et la liste se recharge (`createCompte`).
* **Supprimer** demande une confirmation, puis affiche « Compte supprimé. » ; la ligne disparaît (`deleteCompte`).

## 6. Résumé pour le QCM

* **ksoap2-android** : client SOAP léger pour Android. Il **ne génère pas de stubs** à partir du WSDL : on construit les requêtes à la main (`SoapObject`).
* **`SoapObject(namespace, methodName)`** représente la requête. Le *namespace* doit être le `targetNamespace` du WSDL et le nom celui de l'opération. Les paramètres se passent avec `addProperty(nom, valeur)`, en utilisant le nom de `@WebParam`.
* **`SoapSerializationEnvelope(SoapEnvelope.VER11)`** est l'enveloppe SOAP 1.1 (`VER12` pour SOAP 1.2).
  * `dotNet = false` pour un service Java ;
  * `setOutputSoapObject(request)` place la requête dans le Body ;
  * `bodyIn` contient la réponse complète (`SoapObject`) ;
  * `response` contient la valeur de retour (souvent un `SoapPrimitive`).
* **`HttpTransportSE(url).call(soapAction, envelope)`** envoie la requête en HTTP POST. La `soapAction` peut être `""` avec CXF.
* **`MarshalFloat`** est nécessaire pour envoyer `Double`/`Float`. `Integer`, `Long`, `String` et `Boolean` sont gérés nativement.
* **`getProperty(i)`, `propertyCount`, `getPropertySafelyAsString("nom")`** servent à lire la réponse XML.
* **10.0.2.2** = le localhost du PC vu depuis l'émulateur.
* **Permission `INTERNET`** + **`usesCleartextTraffic="true"`** pour faire du HTTP non sécurisé.
* **Pas de réseau sur le thread principal** (`NetworkOnMainThreadException`). Il faut utiliser des **coroutines** : `lifecycleScope.launch(Dispatchers.IO)` puis `withContext(Dispatchers.Main)` pour l'UI. `lifecycleScope` annule les tâches quand l'activité est détruite.
* **RecyclerView** = `Adapter` + `ViewHolder` + `LayoutManager` (`LinearLayoutManager`). `notifyDataSetChanged()` rafraîchit tout, `notifyItemRemoved(pos)` une seule ligne.
* **data class** Kotlin : génère `equals`/`hashCode`/`toString`/`copy`. **enum class** pour COURANT/EPARGNE ; `TypeCompte.valueOf("COURANT")` convertit le texte reçu.
* **MaterialAlertDialogBuilder** pour les boîtes de dialogue (`setView`, `setPositiveButton`, `setNegativeButton`) ; **Chip**, **MaterialButton**, **TextInputLayout** viennent de Material Components.
* SOAP comparé à REST :
  * SOAP utilise un contrat **WSDL** et toujours du **XML**, transporte une enveloppe Header/Body et est plus lourd ;
  * REST repose sur les ressources et les verbes HTTP, souvent avec du JSON.

  Sur Android, on préfère REST (Retrofit) ; ksoap2 sert à consommer des services SOAP existants.

## 7. Auteur
Abderrahman Ghazouani – Architecture Microservices, TP 14.
