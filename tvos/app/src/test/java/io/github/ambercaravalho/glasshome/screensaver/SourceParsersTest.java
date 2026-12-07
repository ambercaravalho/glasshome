package io.github.ambercaravalho.glasshome.screensaver;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import io.github.ambercaravalho.glasshome.Photo;
import io.github.ambercaravalho.glasshome.PhotoCategory;

import org.junit.Test;

import java.io.IOException;
import java.util.List;

/** Each source's parser on a trimmed copy of what its service answers. */
public class SourceParsersTest {

    private static final String WIKIMEDIA = "{\"batchcomplete\":true,\"query\":{\"pages\":["
            + "{\"pageid\":1,\"ns\":6,\"title\":\"File:Dust Cloud in Etosha National Park.jpg\",\"imageinfo\":[{"
            + "\"size\":4000000,\"width\":3199,\"height\":2133,\"thumburl\":\"https://upload.wikimedia.org/wikipedia/commons/5/5a/"
            + "Dust_Cloud_in_Etosha_National_Park.jpg?utm_source=commons.wikimedia.org\",\"thumbwidth\":3199,"
            + "\"url\":\"https://upload.wikimedia.org/wikipedia/commons/5/5a/Dust_Cloud_in_Etosha_National_Park.jpg\","
            + "\"extmetadata\":{\"ObjectName\":{\"value\":\"Dust Cloud in Etosha National Park\"},"
            + "\"Artist\":{\"value\":\"<a href=\\\"//commons.wikimedia.org/wiki/User:Y\\\" title=\\\"User:Y\\\">Yathin S Krishnappa</a>\"},"
            + "\"LicenseShortName\":{\"value\":\"CC BY-SA 3.0\"}}}]},"
            + "{\"pageid\":2,\"ns\":6,\"title\":\"File:Venus_globe.jpg\",\"imageinfo\":[{\"width\":4096,\"height\":4096,"
            + "\"thumburl\":\"https://upload.wikimedia.org/x/Venus_globe.jpg\"}]},"
            + "{\"pageid\":3,\"ns\":6,\"title\":\"File:Lake_Bled_at_dawn.jpg\",\"imageinfo\":[{\"width\":6000,\"height\":3000,"
            + "\"thumburl\":\"https://upload.wikimedia.org/thumb/Lake_Bled.jpg/3840px-Lake_Bled.jpg\","
            + "\"extmetadata\":{\"LicenseShortName\":{\"value\":\"Public domain\"}}}]}]}}";

    private static final String UNSPLASH = "[{\"id\":\"abc\",\"width\":6000,\"height\":4000,"
            + "\"description\":null,\"alt_description\":\"a mountain lake at sunrise\","
            + "\"urls\":{\"raw\":\"https://images.unsplash.com/photo-1?ixid=M3w\"},"
            + "\"links\":{\"download_location\":\"https://api.unsplash.com/photos/abc/download?ixid=M3w\"},"
            + "\"user\":{\"name\":\"Jane Doe\"}},"
            + "{\"id\":\"tall\",\"width\":3000,\"height\":4500,\"urls\":{\"raw\":\"https://images.unsplash.com/photo-2\"},"
            + "\"user\":{\"name\":\"X\"}}]";

    private static final String NASA = "{\"collection\":{\"metadata\":{\"total_hits\":316},\"items\":["
            + "{\"href\":\"https://images-assets.nasa.gov/image/PIA14417/collection.json\",\"data\":[{\"center\":\"JPL\","
            + "\"nasa_id\":\"PIA14417\",\"secondary_creator\":\"NASA/JPL-Caltech/Harvard-Smithsonian CfA\","
            + "\"title\":\"Weighing in on the Dumbbell Nebula\"}],\"links\":["
            + "{\"href\":\"https://images-assets.nasa.gov/image/PIA14417/PIA14417~medium.jpg\",\"rel\":\"alternate\",\"width\":1280,\"height\":640},"
            + "{\"href\":\"https://images-assets.nasa.gov/image/PIA14417/PIA14417~orig.jpg\",\"rel\":\"canonical\",\"width\":2800,\"height\":1400,\"size\":490000}]},"
            + "{\"data\":[{\"center\":\"GSFC\",\"nasa_id\":\"BIG\",\"title\":\"Huge\"}],\"links\":["
            + "{\"href\":\"http://images-assets.nasa.gov/image/BIG/BIG~orig.jpg\",\"rel\":\"canonical\",\"width\":12000,\"height\":6000,\"size\":90000000},"
            + "{\"href\":\"http://images-assets.nasa.gov/image/BIG/BIG~large.jpg\",\"rel\":\"alternate\",\"width\":1920,\"height\":960}]},"
            + "{\"data\":[{\"nasa_id\":\"SMALL\",\"title\":\"Ant Nebula\"}],\"links\":["
            + "{\"href\":\"https://images-assets.nasa.gov/image/SMALL/SMALL~orig.jpg\",\"rel\":\"canonical\",\"width\":1072,\"height\":708}]},"
            + "{\"data\":[{\"nasa_id\":\"NOSIZE\",\"title\":\"Unknown\"}],\"links\":["
            + "{\"href\":\"https://images-assets.nasa.gov/image/NOSIZE/NOSIZE~orig.jpg\",\"rel\":\"canonical\"}]}]}}";

    private static final String ARTIC = "{\"pagination\":{\"total\":62318},\"data\":["
            + "{\"id\":1,\"title\":\"A Sunday on La Grande Jatte \\u2014 1884\",\"artist_title\":\"Georges Seurat\","
            + "\"date_display\":\"1884\\u201386\",\"image_id\":\"2d484387-2509-5e8e-2c43-22f9981972eb\","
            + "\"thumbnail\":{\"width\":5000,\"height\":3352}},"
            + "{\"id\":2,\"title\":\"Small\",\"artist_title\":null,\"date_display\":\"c. 1560\","
            + "\"image_id\":\"1e452e34-3a2b-0dca-35c3-c7236c612985\",\"thumbnail\":{\"width\":2000,\"height\":1200}},"
            + "{\"id\":3,\"title\":\"No image\",\"image_id\":null,\"thumbnail\":null},"
            + "{\"id\":4,\"title\":\"Bad id\",\"image_id\":\"../x\",\"thumbnail\":{\"width\":5000,\"height\":3000}}],"
            + "\"config\":{\"iiif_url\":\"https://www.artic.edu/iiif/2\"}}";

    @Test
    public void wikimedia() throws IOException {
        List<Photo> photos = WikimediaSource.parse(WIKIMEDIA);
        assertEquals(2, photos.size());
        Photo p = photos.get(0);
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/5/5a/Dust_Cloud_in_Etosha_National_Park.jpg", p.url);
        assertEquals("Dust Cloud in Etosha National Park", p.title);
        assertEquals("Yathin S Krishnappa, CC BY-SA 3.0", p.credit);
        assertEquals(3199, p.width);
        Photo q = photos.get(1);
        assertEquals("Lake Bled at dawn", q.title);
        assertEquals("Public domain", q.credit);
        assertTrue(WikimediaSource.parse("{\"batchcomplete\":true}").isEmpty());
        assertEquals("Lake Bled", WikimediaSource.fileTitle("File:Lake_Bled.jpg"));
    }

    @Test
    public void wikimediaAsksForWideFeaturedPictures() {
        PhotoCategory c = new WikimediaSource().categories().get(0);
        String url = WikimediaSource.url(c, 3840);
        assertTrue(url.startsWith("https://commons.wikimedia.org/w/api.php?"));
        assertTrue(url.contains("gsrsort=random"));
        assertTrue(url.contains("iiurlwidth=3840"));
        assertTrue(url.contains("deepcat%3A%22Featured_pictures_of_landscapes%22%20filew%3A%3E2400"));
        assertTrue(WikimediaSource.url(c, 1920).contains("iiurlwidth=1920"));
    }

    @Test
    public void unsplash() throws IOException {
        List<Photo> photos = UnsplashSource.parse(UNSPLASH, 3840);
        assertEquals(1, photos.size());
        Photo p = photos.get(0);
        assertEquals("https://images.unsplash.com/photo-1?ixid=M3w&w=3840&q=85&fm=jpg&fit=max", p.url);
        assertEquals("A mountain lake at sunrise", p.title);
        assertEquals("Photo by Jane Doe on Unsplash", p.credit);
        assertEquals("https://api.unsplash.com/photos/abc/download?ixid=M3w", p.trackUrl);
    }

    @Test
    public void unsplashNeedsItsKey() {
        try {
            new UnsplashSource().fetch(null, new UnsplashSource().categories(), 1920, null);
            fail("fetched without a key");
        } catch (IOException expected) {
            // No key, no request.
        }
    }

    @Test
    public void nasa() throws IOException {
        List<Photo> photos = NasaSource.parse(NASA);
        assertEquals(2, photos.size());
        Photo p = photos.get(0);
        assertEquals("https://images-assets.nasa.gov/image/PIA14417/PIA14417~orig.jpg", p.url);
        assertEquals("Weighing in on the Dumbbell Nebula", p.title);
        assertEquals("NASA/JPL-Caltech/Harvard-Smithsonian CfA", p.credit);
        Photo big = photos.get(1);
        assertEquals("https://images-assets.nasa.gov/image/BIG/BIG~large.jpg", big.url);
        assertEquals("NASA GSFC", big.credit);
        assertNull(big.trackUrl);
    }

    @Test
    public void artic() throws IOException {
        List<Photo> photos = ArticSource.parse(ARTIC);
        assertEquals(1, photos.size());
        Photo p = photos.get(0);
        assertEquals("https://www.artic.edu/iiif/2/2d484387-2509-5e8e-2c43-22f9981972eb/full/3000,/0/default.jpg", p.url);
        assertEquals("A Sunday on La Grande Jatte \u2014 1884", p.title);
        assertEquals("Georges Seurat, 1884\u201386", p.credit);
        assertEquals(ArticSource.WIDTH, p.width);
        assertEquals(2011, p.height);
    }

    @Test
    public void notTheApiIsAnError() {
        String[] bad = {"<html>", "[]"};
        for (String json : bad) {
            try {
                WikimediaSource.parse(json);
                fail("parsed " + json);
            } catch (IOException expected) {
                // A page that is not the API's JSON is a failed fetch.
            }
        }
        try {
            UnsplashSource.parse("{\"errors\":[\"OAuth error\"]}", 1920);
            fail("parsed an error object");
        } catch (IOException expected) {
            // Unsplash answers an object, not a list, when the key is wrong.
        }
    }
}
