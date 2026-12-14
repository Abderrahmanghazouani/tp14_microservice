package ma.projet.soapclient.ws

import android.util.Log
import ma.projet.soapclient.beans.Compte
import ma.projet.soapclient.beans.TypeCompte
import org.ksoap2.SoapEnvelope
import org.ksoap2.serialization.MarshalFloat
import org.ksoap2.serialization.SoapObject
import org.ksoap2.serialization.SoapSerializationEnvelope
import org.ksoap2.transport.HttpTransportSE
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Client SOAP (ksoap2) du service BanqueWS du TP13.
 * WSDL : http://localhost:8082/services/ws?wsdl
 * Depuis l'émulateur Android, la machine hôte (localhost du PC) = 10.0.2.2
 */
class Service {
    // targetNamespace du WSDL TP13 = package Java inversé (com.example.demo.ws)
    private val NAMESPACE = "http://ws.demo.example.com/"
    private val URL = "http://10.0.2.2:8082/services/ws"
    private val METHOD_GET_COMPTES = "getComptes"
    private val METHOD_CREATE_COMPTE = "createCompte"
    private val METHOD_DELETE_COMPTE = "deleteCompte"

    private val TAG = "SoapService"

    /** Construit une enveloppe SOAP 1.1 autour de la requête. */
    private fun envelope(request: SoapObject) =
        SoapSerializationEnvelope(SoapEnvelope.VER11).apply {
            dotNet = false             // service Java (CXF), pas .NET
            implicitTypes = true       // pas d'attributs xsi:type sur les paramètres
            setOutputSoapObject(request)
            MarshalFloat().register(this) // sans ça ksoap2 ne sait pas sérialiser un Double
        }

    /**
     * Récupère la liste des comptes via le service SOAP.
     */
    fun getComptes(): List<Compte> {
        val request = SoapObject(NAMESPACE, METHOD_GET_COMPTES)
        val envelope = envelope(request)
        val transport = HttpTransportSE(URL)
        val comptes = mutableListOf<Compte>()

        try {
            transport.call("", envelope)
            val response = envelope.bodyIn as SoapObject
            // Chaque élément <return> de getComptesResponse est un compte
            for (i in 0 until response.propertyCount) {
                val soapCompte = response.getProperty(i) as SoapObject
                val compte = Compte(
                    id = soapCompte.getPropertySafelyAsString("id")?.toLongOrNull(),
                    solde = soapCompte.getPropertySafelyAsString("solde")?.toDoubleOrNull() ?: 0.0,
                    dateCreation = parseDate(soapCompte.getPropertySafelyAsString("dateCreation")),
                    type = TypeCompte.valueOf(soapCompte.getPropertySafelyAsString("type"))
                )
                comptes.add(compte)
            }
            Log.d(TAG, "getComptes -> ${comptes.size} compte(s)")
        } catch (e: Exception) {
            Log.e(TAG, "getComptes a échoué", e)
            throw e
        }

        return comptes
    }

    /**
     * Crée un nouveau compte via le service SOAP.
     * @param solde Solde initial du compte.
     * @param type Type du compte (COURANT ou EPARGNE).
     */
    fun createCompte(solde: Double, type: TypeCompte): Boolean {
        val request = SoapObject(NAMESPACE, METHOD_CREATE_COMPTE).apply {
            addProperty("solde", solde)
            addProperty("type", type.name)
        }
        val envelope = envelope(request)
        val transport = HttpTransportSE(URL)

        return try {
            transport.call("", envelope)
            Log.d(TAG, "createCompte($solde, $type) OK -> ${envelope.bodyIn}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "createCompte a échoué", e)
            false
        }
    }

    /**
     * Supprime un compte en fonction de son ID via le service SOAP.
     * @param id Identifiant du compte à supprimer.
     */
    fun deleteCompte(id: Long): Boolean {
        val request = SoapObject(NAMESPACE, METHOD_DELETE_COMPTE).apply {
            addProperty("id", id)
        }
        val envelope = envelope(request)
        val transport = HttpTransportSE(URL)

        return try {
            transport.call("", envelope)
            // La réponse est un SoapPrimitive ("true"/"false"), pas un Boolean Kotlin
            val ok = envelope.response.toString().toBoolean()
            Log.d(TAG, "deleteCompte($id) -> $ok")
            ok
        } catch (e: Exception) {
            Log.e(TAG, "deleteCompte a échoué", e)
            false
        }
    }

    /** JAXB renvoie un xs:dateTime ("2026-12-14T00:00:00+01:00") : on garde la partie date. */
    private fun parseDate(value: String?): Date =
        try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value ?: "") ?: Date()
        } catch (e: Exception) {
            Date()
        }
}
