package com.example.utils

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.math.BigInteger
import java.security.*
import java.security.cert.X509Certificate
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.security.auth.x500.X500Principal
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.security.spec.X509EncodedKeySpec

class AppSigner {

    data class KeyConfig(
        val alias: String,
        val storePass: CharArray,
        val keyPass: CharArray,
        val cn: String = "APK Editor User",
        val ou: String = "Engineering",
        val o: String = "AppStudio",
        val l: String = "San Francisco",
        val st: String = "California",
        val c: String = "US"
    )

    /**
     * Generates a self-signed Keystore (PKCS12 format) and saves it to a file.
     */
    fun createKeystore(file: File, config: KeyConfig): KeyStore {
        // Add BouncyCastle provider if not already registered
        Security.addProvider(org.bouncycastle.jce.provider.BouncyCastleProvider())

        val keyPairGenerator = KeyPairGenerator.getInstance("RSA", "BC")
        keyPairGenerator.initialize(2048)
        val keyPair = keyPairGenerator.generateKeyPair()

        val startDate = Date(System.currentTimeMillis() - 24 * 60 * 60 * 1000)
        val endDate = Date(System.currentTimeMillis() + 25L * 365 * 24 * 60 * 60 * 1000) // 25 years validity

        val dn = "CN=${config.cn}, OU=${config.ou}, O=${config.o}, L=${config.l}, ST=${config.st}, C=${config.c}"
        val issuerName = X500Name(dn)
        val subjectName = X500Name(dn)

        val serial = BigInteger.valueOf(System.currentTimeMillis())
        val certBuilder = JcaX509v3CertificateBuilder(
            issuerName,
            serial,
            startDate,
            endDate,
            subjectName,
            keyPair.public
        )

        val contentSigner = JcaContentSignerBuilder("SHA256withRSA").setProvider("BC").build(keyPair.private)
        val certHolder = certBuilder.build(contentSigner)
        val certificate = JcaX509CertificateConverter().setProvider("BC").getCertificate(certHolder)

        val keyStore = KeyStore.getInstance("PKCS12")
        keyStore.load(null, null)
        keyStore.setKeyEntry(
            config.alias,
            keyPair.private,
            config.keyPass,
            arrayOf(certificate)
        )

        FileOutputStream(file).use { fos ->
            keyStore.store(fos, config.storePass)
        }

        return keyStore
    }

    /**
     * Signs an APK file using v1 signatures (JAR short-hand signature) entirely on-device.
     */
    fun signApk(
        unsignedApk: File,
        signedApk: File,
        keystoreFile: File,
        config: KeyConfig
    ) {
        Security.addProvider(org.bouncycastle.jce.provider.BouncyCastleProvider())

        val keyStore = KeyStore.getInstance("PKCS12")
        keystoreFile.inputStream().use { fis ->
            keyStore.load(isToNullStream(fis), config.storePass)
        }

        val privateKey = keyStore.getKey(config.alias, config.keyPass) as PrivateKey
        val cert = keyStore.getCertificate(config.alias) as X509Certificate

        ZipFile(unsignedApk).use { zipFile ->
            ZipOutputStream(FileOutputStream(signedApk)).use { zos ->
                val entries = zipFile.entries()
                val manifestEntries = mutableMapOf<String, String>()

                // 1. Calculate digests for all standard contents to build standard manifest
                val md = MessageDigest.getInstance("SHA-256")
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    // Skip existing signature files
                    if (entry.name.startsWith("META-INF/") && (
                        entry.name.endsWith(".SF") ||
                        entry.name.endsWith(".RSA") ||
                        entry.name.endsWith(".DSA") ||
                        entry.name.endsWith(".EC") ||
                        entry.name.equals("META-INF/MANIFEST.MF")
                    )) {
                        continue
                    }

                    val newEntry = ZipEntry(entry.name)
                    newEntry.method = entry.method
                    if (entry.method == ZipEntry.STORED) {
                        newEntry.size = entry.size
                        newEntry.compressedSize = entry.compressedSize
                        newEntry.crc = entry.crc
                    }
                    zos.putNextEntry(newEntry)

                    val entryBytes = zipFile.getInputStream(entry).use { it.readBytes() }
                    zos.write(entryBytes)
                    zos.closeEntry()

                    md.reset()
                    val digest = md.digest(entryBytes)
                    val base64Digest = Base64.getEncoder().encodeToString(digest)
                    manifestEntries[entry.name] = base64Digest
                }

                // 2. Generate MANIFEST.MF content
                val manifestSb = StringBuilder()
                manifestSb.append("Manifest-Version: 1.0\n")
                manifestSb.append("Created-By: 1.0 (APK Editor Pro On-Device Signer)\n\n")

                for ((name, digest) in manifestEntries) {
                    manifestSb.append("Name: $name\n")
                    manifestSb.append("SHA-256-Digest: $digest\n\n")
                }

                val manifestBytes = manifestSb.toString().toByteArray(Charsets.UTF_8)

                // Write MANIFEST.MF
                zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                zos.write(manifestBytes)
                zos.closeEntry()

                // 3. Generate Signature File (.SF)
                val sfSb = StringBuilder()
                sfSb.append("Signature-Version: 1.0\n")
                sfSb.append("SHA-256-Digest-Manifest: ${Base64.getEncoder().encodeToString(md.digest(manifestBytes))}\n")
                sfSb.append("Created-By: 1.0 (APK Editor Pro On-Device Signer)\n\n")

                for ((name, digest) in manifestEntries) {
                    val entryManifestHeader = "Name: $name\nSHA-256-Digest: $digest\n\n".toByteArray(Charsets.UTF_8)
                    val sectionDigest = md.digest(entryManifestHeader)
                    sfSb.append("Name: $name\n")
                    sfSb.append("SHA-256-Digest: ${Base64.getEncoder().encodeToString(sectionDigest)}\n\n")
                }

                val sfBytes = sfSb.toString().toByteArray(Charsets.UTF_8)
                zos.putNextEntry(ZipEntry("META-INF/CERT.SF"))
                zos.write(sfBytes)
                zos.closeEntry()

                // 4. Generate Signature Block (.RSA) containing the PCKS7 CMS structure
                val signature = Signature.getInstance("SHA256withRSA", "BC")
                signature.initSign(privateKey)
                signature.update(sfBytes)
                val signatureBytes = signature.sign()

                val rsaBytes = generatePkcs7SignatureBlock(privateKey, signatureBytes, cert)
                zos.putNextEntry(ZipEntry("META-INF/CERT.RSA"))
                zos.write(rsaBytes)
                zos.closeEntry()
            }
        }
    }

    private fun isToNullStream(stream: InputStream): InputStream {
        return stream
    }

    /**
     * Handcrafts a basic DER-encoded PKCS7 CMS signature block containing the self-signed cert and signature.
     */
    private fun generatePkcs7SignatureBlock(privateKey: PrivateKey, signature: ByteArray, cert: X509Certificate): ByteArray {
        val signer = org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoGeneratorBuilder()
            .setProvider("BC")
            .build("SHA256withRSA", privateKey, cert)

        val generator = org.bouncycastle.cms.CMSSignedDataGenerator()
        generator.addSignerInfoGenerator(signer)
        
        val list = ArrayList<org.bouncycastle.cert.X509CertificateHolder>()
        list.add(org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(cert))
        val certs = org.bouncycastle.util.CollectionStore(list)
        generator.addCertificates(certs)

        val msg = org.bouncycastle.cms.CMSProcessableByteArray(signature)
        val signedData = generator.generate(msg, false)
        return signedData.encoded
    }
}
