package com.suiyu.storage

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.*
import org.junit.Test

class DavTest {
  @Test
  fun httpsDavRoundTrip() {
    val cert =
        HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
    val key = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    val client =
        OkHttpClient.Builder()
            .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
            .build()
    MockWebServer().use { server ->
      server.useHttps(key.sslSocketFactory(), false)
      server.start(java.net.InetAddress.getByName("localhost"), 0)
      val dav = Dav(server.url("/archive/").toString(), "demo", "local-test", client)
      val payload = "test".toByteArray()
      val name = "suiyu-${"a".repeat(32)}-${System.currentTimeMillis()}-${digest(payload)}.suiyu"
      server.enqueue(MockResponse().setResponseCode(201))
      server.enqueue(MockResponse().setBody("test"))
      server.enqueue(
          MockResponse()
              .setResponseCode(207)
              .setBody(
                  "<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>/archive/$name</d:href></d:response><d:response><d:href>/other/$name</d:href></d:response></d:multistatus>",
              ),
      )
      server.enqueue(MockResponse().setResponseCode(204))
      server.enqueue(MockResponse().setResponseCode(401))
      dav.put(name, payload)
      assertArrayEquals(payload, checkedFile(name, dav.get(name)))
      assertEquals(listOf(name), dav.list())
      dav.delete(name)
      assertThrows(java.io.IOException::class.java) { dav.list() }
      assertEquals(
          listOf("PUT", "GET", "PROPFIND", "DELETE", "PROPFIND"),
          List(5) { server.takeRequest().method },
      )
    }
  }

  @Test
  fun errorsExposeStatusAndConnectionProbe() {
    val cert =
        HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
    val key = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    val client =
        OkHttpClient.Builder()
            .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
            .build()
    MockWebServer().use { server ->
      server.useHttps(key.sslSocketFactory(), false)
      server.start(java.net.InetAddress.getByName("localhost"), 0)
      val dav = Dav("  ${server.url("/dav/")}  ", "demo", "app-password", client)
      // 连接检查：PROPFIND → PUT probe → DELETE probe
      server.enqueue(
          MockResponse()
              .setResponseCode(207)
              .setBody(
                  "<D:multistatus xmlns:D=\"DAV:\"><D:response><D:href>/dav/</D:href></D:response></D:multistatus>",
              ),
      )
      server.enqueue(MockResponse().setResponseCode(201))
      server.enqueue(MockResponse().setResponseCode(204))
      assertEquals(0, dav.check())
      assertEquals(listOf("PROPFIND", "PUT", "DELETE"), List(3) { server.takeRequest().method })
      // 401 带状态码，供 UI 提示检查应用密码
      server.enqueue(
          MockResponse()
              .setResponseCode(401)
              .setBody("<D:error><D:message>bad credentials</D:message></D:error>"),
      )
      val unauthorized = assertThrows(DavException::class.java) { dav.list() }
      assertEquals(401, unauthorized.status)
      assertEquals("PROPFIND", unauthorized.operation)
      assertEquals("PROPFIND", server.takeRequest().method)
      // MKCOL 创建目录
      server.enqueue(MockResponse().setResponseCode(201))
      dav.createDirectory()
      assertEquals("MKCOL", server.takeRequest().method)
      server.enqueue(MockResponse().setResponseCode(409))
      val conflict = assertThrows(DavException::class.java) { dav.list() }
      assertEquals(409, conflict.status)
    }
  }

  @Test
  fun checkCreatesMissingDirectoryRecursively() {
    val cert =
        HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
    val key = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    val client =
        OkHttpClient.Builder()
            .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
            .build()
    MockWebServer().use { server ->
      server.useHttps(key.sslSocketFactory(), false)
      server.start(java.net.InetAddress.getByName("localhost"), 0)
      val dav = Dav(server.url("/dav/archive/").toString(), "demo", "app-password", client)
      // 首次 PROPFIND 404（目录不存在）→ 逐级 MKCOL（父级已存在 405，末级 201）→ 重试检查成功。
      server.enqueue(MockResponse().setResponseCode(404))
      server.enqueue(MockResponse().setResponseCode(405))
      server.enqueue(MockResponse().setResponseCode(201))
      server.enqueue(
          MockResponse()
              .setResponseCode(207)
              .setBody(
                  "<D:multistatus xmlns:D=\"DAV:\"><D:response><D:href>/dav/archive/</D:href></D:response></D:multistatus>",
              ),
      )
      server.enqueue(MockResponse().setResponseCode(201))
      server.enqueue(MockResponse().setResponseCode(204))
      assertEquals(0, dav.check())
      val requests = List(6) { server.takeRequest() }
      assertEquals(
          listOf("PROPFIND", "MKCOL", "MKCOL", "PROPFIND", "PUT", "DELETE"),
          requests.map { it.method },
      )
      assertEquals("/dav/", requests[1].path)
      assertEquals("/dav/archive/", requests[2].path)
      // 备份上传遇到 409 时也会自动建目录并重试一次。
      val payload = "retry".toByteArray()
      val name = "suiyu-${"b".repeat(32)}-${System.currentTimeMillis()}-${digest(payload)}.suiyu"
      server.enqueue(MockResponse().setResponseCode(409))
      server.enqueue(MockResponse().setResponseCode(405))
      server.enqueue(MockResponse().setResponseCode(405))
      server.enqueue(MockResponse().setResponseCode(201))
      dav.put(name, payload)
      val retry = List(4) { server.takeRequest() }
      assertEquals(listOf("PUT", "MKCOL", "MKCOL", "PUT"), retry.map { it.method })
    }
  }

  @Test
  fun checkSkipsForbiddenParentMkcol() {
    // 坚果云对已存在的父级 /dav/ 执行 MKCOL 会返回 403，应跳过并继续创建子目录。
    val cert =
        HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
    val key = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    val client =
        OkHttpClient.Builder()
            .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
            .build()
    MockWebServer().use { server ->
      server.useHttps(key.sslSocketFactory(), false)
      server.start(java.net.InetAddress.getByName("localhost"), 0)
      val dav = Dav(server.url("/dav/岁予/").toString(), "demo", "app-password", client)
      server.enqueue(MockResponse().setResponseCode(404))
      server.enqueue(MockResponse().setResponseCode(403))
      server.enqueue(MockResponse().setResponseCode(201))
      server.enqueue(
          MockResponse()
              .setResponseCode(207)
              .setBody(
                  "<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>/dav/%e5%b2%81%e4%ba%88/</d:href></d:response></d:multistatus>",
              ),
      )
      server.enqueue(MockResponse().setResponseCode(201))
      server.enqueue(MockResponse().setResponseCode(204))
      assertEquals(0, dav.check())
      val requests = List(6) { server.takeRequest() }
      assertEquals(
          listOf("PROPFIND", "MKCOL", "MKCOL", "PROPFIND", "PUT", "DELETE"),
          requests.map { it.method },
      )
    }
  }

  @Test
  fun listsLowercasePercentEncodedChineseHrefs() {
    val cert =
        HeldCertificate.Builder()
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
    val key = HandshakeCertificates.Builder().heldCertificate(cert).build()
    val trust = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
    val client =
        OkHttpClient.Builder()
            .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
            .build()
    MockWebServer().use { server ->
      server.useHttps(key.sslSocketFactory(), false)
      server.start(java.net.InetAddress.getByName("localhost"), 0)
      val dav = Dav(server.url("/dav/岁予/").toString(), "demo", "app-password", client)
      val payload = "encoded".toByteArray()
      val name = "suiyu-${"a".repeat(32)}-1700000000000-${digest(payload)}.suiyu"
      val dir = "%e5%b2%81%e4%ba%88"
      server.enqueue(
          MockResponse()
              .setResponseCode(207)
              .setBody(
                  "<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>/dav/$dir/</d:href></d:response>" +
                      "<d:response><d:href>/dav/$dir/$name</d:href></d:response>" +
                      "<d:response><d:href>/dav/other/$name</d:href></d:response></d:multistatus>",
              ),
      )
      assertEquals(listOf(name), dav.list())
    }
  }
}
