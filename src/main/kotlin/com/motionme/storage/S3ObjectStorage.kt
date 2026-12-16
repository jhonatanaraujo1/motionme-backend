package com.motionme.storage

import com.motionme.config.AppProperties
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.model.CreateBucketRequest
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.HeadBucketRequest
import software.amazon.awssdk.services.s3.model.NoSuchBucketException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.presigner.S3Presigner
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest
import java.io.InputStream
import java.net.URI
import java.time.Duration

@Component
class S3ObjectStorage(props: AppProperties) : ObjectStorage {
    private val log = LoggerFactory.getLogger(javaClass)
    private val bucket = props.storage.bucket
    private val autoCreate = props.storage.autoCreateBucket
    private val credentials = StaticCredentialsProvider.create(
        AwsBasicCredentials.create(props.storage.accessKey, props.storage.secretKey),
    )
    private val s3Config = S3Configuration.builder().pathStyleAccessEnabled(props.storage.pathStyle).build()
    private val endpoint = props.storage.endpoint?.takeIf { it.isNotBlank() }?.let { URI.create(it) }

    private val client: S3Client = S3Client.builder()
        .region(Region.of(props.storage.region))
        .credentialsProvider(credentials)
        .serviceConfiguration(s3Config)
        .apply { endpoint?.let { endpointOverride(it) } }
        .build()

    private val publicEndpoint = props.storage.publicEndpoint?.takeIf { it.isNotBlank() }?.let { URI.create(it) } ?: endpoint

    private val presigner: S3Presigner = S3Presigner.builder()
        .region(Region.of(props.storage.region))
        .credentialsProvider(credentials)
        .serviceConfiguration(s3Config)
        .apply { publicEndpoint?.let { endpointOverride(it) } }
        .build()

    override fun put(key: String, contentType: String, input: InputStream, length: Long) {
        client.putObject(
            PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).build(),
            RequestBody.fromInputStream(input, length),
        )
    }

    override fun presignGet(key: String, ttl: Duration, downloadName: String?): String =
        presigner.presignGetObject(
            GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(
                    GetObjectRequest.builder().bucket(bucket).key(key)
                        // downloadName so leva [a-z0-9._-] (gerado por nos): sem aspas/CRLF possiveis.
                        .apply { if (downloadName != null) responseContentDisposition("attachment; filename=\"$downloadName\"") }
                        .build(),
                )
                .build(),
        ).url().toString()

    override fun download(key: String, sink: java.nio.file.Path) {
        java.nio.file.Files.deleteIfExists(sink) // getObject(ResponseTransformer.toFile) falha se o destino existir
        client.getObject(GetObjectRequest.builder().bucket(bucket).key(key).build(), sink)
    }

    override fun delete(key: String) {
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build())
    }

    override fun ping() {
        client.headBucket(HeadBucketRequest.builder().bucket(bucket).build())
    }

    /** Somente dev (STORAGE_AUTO_CREATE_BUCKET=true). Em producao o bucket e provisionado fora do app. */
    @PostConstruct
    fun ensureBucket() {
        if (!autoCreate) return
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(bucket).build())
        } catch (e: NoSuchBucketException) {
            client.createBucket(CreateBucketRequest.builder().bucket(bucket).build())
            log.info("Created bucket {}", bucket)
        } catch (e: Exception) {
            log.warn("Could not verify bucket {} at startup: {}", bucket, e.message)
        }
    }

    @PreDestroy
    fun close() {
        client.close()
        presigner.close()
    }
}
