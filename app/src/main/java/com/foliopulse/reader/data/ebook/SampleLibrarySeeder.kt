package com.foliopulse.reader.data.ebook

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object SampleLibrarySeeder {

    /**
     * Writes a genuine valid EPUB 2/3 archive containing a welcome guide into [targetFile].
     */
    fun createWelcomeEpub(targetFile: File) {
        targetFile.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(targetFile)).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addEntry("mimetype", "application/epub+zip")
            addEntry(
                "META-INF/container.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>"""
            )
            addEntry(
                "OEBPS/content.opf",
                """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" unique-identifier="BookId" version="2.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>Welcome to FolioPulse</dc:title>
    <dc:creator>FolioPulse Editorial</dc:creator>
    <dc:language>en</dc:language>
    <dc:description>Your quick-start handbook for reading DRM-free EPUB, PDF, and Markdown books alongside Amazon Kindle Cloud Reader and live Tech, Auto, Gaming, and Space RSS feeds.</dc:description>
  </metadata>
  <manifest>
    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
    <item id="ch1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
    <item id="ch3" href="ch3.xhtml" media-type="application/xhtml+xml"/>
  </manifest>
  <spine toc="ncx">
    <itemref idref="ch1"/>
    <itemref idref="ch2"/>
    <itemref idref="ch3"/>
  </spine>
</package>"""
            )
            addEntry(
                "OEBPS/toc.ncx",
                """<?xml version="1.0" encoding="UTF-8"?>
<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
  <head><meta name="dtb:uid" content="foliopulse-welcome-1"/></head>
  <docTitle><text>Welcome to FolioPulse</text></docTitle>
  <navMap>
    <navPoint id="np-1" playOrder="1">
      <navLabel><text>1. Your Distraction-Free E-Reader</text></navLabel>
      <content src="ch1.xhtml"/>
    </navPoint>
    <navPoint id="np-2" playOrder="2">
      <navLabel><text>2. Accessing Amazon Kindle Books</text></navLabel>
      <content src="ch2.xhtml"/>
    </navPoint>
    <navPoint id="np-3" playOrder="3">
      <navLabel><text>3. Tech, Auto, Gaming &amp; Space News</text></navLabel>
      <content src="ch3.xhtml"/>
    </navPoint>
  </navMap>
</ncx>"""
            )
            addEntry(
                "OEBPS/ch1.xhtml",
                """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>Your Distraction-Free E-Reader</title></head>
<body>
  <h1>1. Your Distraction-Free E-Reader</h1>
  <p>Welcome to FolioPulse—a unified reading sanctuary designed for long-form books and fast-moving journalism alike.</p>
  <p>Tap the import button in the Library tab to add your own DRM-free EPUB, PDF, Markdown, HTML, or plain-text books directly from your Android device storage. Your reading progress, current chapter, and bookmarks are saved automatically in your local database.</p>
  <p>Tap the center of the page at any time while reading to reveal the typography studio. You can switch between Paper, Sepia, Slate Dark, and pure AMOLED themes, choose Serif, Sans-Serif, or Monospace fonts, and fine-tune font size and line spacing.</p>
  <blockquote>Good typography disappears so only the author's voice remains.</blockquote>
</body>
</html>"""
            )
            addEntry(
                "OEBPS/ch2.xhtml",
                """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>Accessing Amazon Kindle Books</title></head>
<body>
  <h1>2. Accessing Amazon Kindle Books</h1>
  <p>Amazon Kindle books are protected by Amazon's DRM ecosystem. FolioPulse integrates cleanly and securely with your Kindle library in two ways without violating DRM:</p>
  <ul>
    <li>Embedded Kindle Cloud Reader: Open the Kindle tab to sign in directly to your official Amazon account (Amazon.com, Amazon.ca, Amazon.co.uk, and more) and read your Kindle library inside FolioPulse with persistent sign-in cookies and optional Sepia or Dim night-reading tints.</li>
    <li>One-Tap Kindle App Handoff: If you have the official Amazon Kindle Android app installed on your device, tap the Kindle App button in the toolbar to jump straight into your downloaded offline Kindle library.</li>
  </ul>
  <p>For DRM-free ebooks you own—such as Project Gutenberg classics, Standard Ebooks, technical manuals, or DRM-free indie releases—import them into the Library tab for full native offline rendering.</p>
</body>
</html>"""
            )
            addEntry(
                "OEBPS/ch3.xhtml",
                """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml">
<head><title>Tech, Auto, Gaming &amp; Space News</title></head>
<body>
  <h1>3. Tech, Auto, Gaming &amp; Space News</h1>
  <p>Switch to the News tab to browse curated feeds covering Technology, Automotive, Gaming, and Space exploration—including Ars Technica, The Verge, Hacker News, Motor1, Car and Driver, IGN, PC Gamer, NASA, Space.com, and NASASpaceFlight.</p>
  <p>Every article opens in the same calm reader view as your books. If an RSS feed only publishes a short teaser, tap Fetch Full Article to extract the full readable story, or bookmark articles to read offline later.</p>
  <p>Visit the Feeds tab to add any custom RSS or Atom feed URL, toggle individual sources on or off, or export your entire subscription list as standard OPML 2.0.</p>
</body>
</html>"""
            )
        }
    }

    fun createSpaceflightSampleMarkdown(targetFile: File) {
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(
            """
            # Orbital Horizons: A Brief History of Spaceflight

            ## Chapter 1: Breaking the Gravity Well
            For millennia, humanity gazed upward at wandering points of light without knowing the mechanics that held them aloft. That changed when Isaac Newton unified falling apples and orbiting moons under a single inverse-square law of gravitation.

            By the mid-twentieth century, liquid-fueled rocketry turned orbital velocity from chalk on a blackboard into thunder over launch pads. On October 4, 1957, a polished metal sphere no larger than a beach ball broadcast steady radio pulses across every continent, inaugurating the Space Age.

            > The Earth is the cradle of humanity, but mankind cannot stay in the cradle forever.

            ## Chapter 2: Footprints on the Sea of Tranquility
            Reaching low Earth orbit was an engineering triumph; crossing 384,000 kilometers of cislunar space demanded an unprecedented synthesis of guidance computers, cryogenic propulsion, and human nerve.

            The Saturn V launch vehicle stood 110 meters tall and burned kerosene and liquid oxygen at rates that defied intuition. When Apollo 11's lunar module Eagle settled onto Mare Tranquillitatis in July 1969, hundreds of millions watched ghostly black-and-white television frames relayed from another world.

            ## Chapter 3: The Reusable Frontier
            Modern spaceflight is defined by cadence and reusability. Orbital-class boosters now descend through hypersonic plasma and touch down vertically on autonomous ocean droneships, turning once-expendable hardware into fleet vehicles.

            At the same time, deep-space observatories stationed at the Sun-Earth L2 Lagrange point peer back toward the universe's earliest galaxies, while international crews prepare sustainable lunar surface habitats and future voyages toward Mars.
            """.trimIndent()
        )
    }
}
