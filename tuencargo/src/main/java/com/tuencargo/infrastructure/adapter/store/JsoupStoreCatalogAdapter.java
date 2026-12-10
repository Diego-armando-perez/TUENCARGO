package com.tuencargo.infrastructure.adapter.store;

import com.tuencargo.application.ports.out.StoreCatalogPort;
import com.tuencargo.domain.exception.DomainException;
import com.tuencargo.domain.model.StoreOffer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adaptador real del catálogo de tiendas: descarga el enlace y extrae nombre,
 * precio, imagen y peso del HTML con Jsoup.
 *
 * <p>Primero intenta JSON-LD ({@code schema.org/Product}), que publican muchas
 * tiendas. Si no existe, usa selectores CSS propios de Amazon, eBay y Walmart y,
 * como último recurso, un precio único en el texto de la página.</p>
 *
 * <p>Las tiendas pueden responder 403 o exigir JavaScript; en ese caso el
 * servicio devuelve un {@link DomainException} con un mensaje claro. El modo se
 * activa con {@code tuencargo.integrations.store=scraping}.</p>
 */
@Component
@ConditionalOnProperty(prefix = "tuencargo.integrations", name = "store",
        havingValue = "scraping")
public class JsoupStoreCatalogAdapter implements StoreCatalogPort {

    private static final Logger log = LoggerFactory.getLogger(JsoupStoreCatalogAdapter.class);

    private static final Pattern WEIGHT = Pattern.compile(
            "(?i)(?:item|product|shipping)?\\s*weight\\s*[:\\-]?\\s*"
                    + "([0-9]+(?:[.,][0-9]+)?)\\s*(pounds?|lbs?|ounces?|oz|kilograms?|kg|grams?|g)\\b");
    private static final Pattern ANY_WEIGHT = Pattern.compile(
            "(?i)\\b([0-9]+(?:[.,][0-9]+)?)\\s*(pounds?|lbs?|ounces?|oz|kilograms?|kg|grams?|g)\\b");
    private static final Pattern ANY_PRICE = Pattern.compile("\\$\\s?([0-9][0-9,]*\\.[0-9]{2})");

    private final ObjectMapper mapper;
    private final String userAgent;
    private final long timeoutMillis;
    private final BigDecimal defaultWeightLb;

    public JsoupStoreCatalogAdapter(
            ObjectMapper mapper,
            @Value("${tuencargo.store.user-agent:Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36}")
            String userAgent,
            @Value("${tuencargo.store.timeout-seconds:15}") long timeoutSeconds,
            @Value("${tuencargo.store.default-weight-lb:1.0}") BigDecimal defaultWeightLb) {
        this.mapper = mapper;
        this.userAgent = userAgent;
        this.timeoutMillis = timeoutSeconds * 1000;
        this.defaultWeightLb = defaultWeightLb;
    }

    @Override
    public List<StoreOffer> findOffers(String productUrl) {
        if (productUrl == null || productUrl.isBlank()) {
            return List.of();
        }
        String url = productUrl.trim();
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw new DomainException("El link no es una URL válida");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new DomainException("El link debe iniciar con http:// o https://");
        }
        try {
            Document document = Jsoup.connect(url)
                    .userAgent(userAgent)
                    .timeout(Math.toIntExact(timeoutMillis))
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Accept", "text/html,application/xhtml+xml")
                    .maxBodySize(4 * 1024 * 1024)
                    .followRedirects(true)
                    .get();
            return List.of(parse(document, url));
        } catch (org.jsoup.HttpStatusException ex) {
            throw new DomainException("La tienda respondió HTTP " + ex.getStatusCode()
                    + ". Puede estar bloqueando el scraping; prueba otro enlace "
                    + "o usa tuencargo.integrations.store=mock");
        } catch (IOException ex) {
            throw new DomainException("No se pudo leer la tienda: " + ex.getMessage());
        }
    }

    StoreOffer parse(Document document, String url) {
        JsonNode product = productJsonLd(document);

        String name = firstNonBlank(
                text(product == null ? null : product.get("name")),
                textOf(document, "#productTitle", "#title", "h1[itemprop=name]",
                        "h1.x-item-title__mainTitle span", "h1.it-ttl", "h1"),
                meta(document, "meta[property=og:title]"),
                trimStoreSuffix(document.title()),
                slug(url));
        if (name == null) {
            throw new DomainException("La tienda no publica el nombre del producto");
        }

        String currency = firstNonBlank(currencyJsonLd(product),
                meta(document, "meta[property=product:price:currency]"), "USD");
        if (currency != null && !currency.equalsIgnoreCase("USD")) {
            throw new DomainException("La tienda no publica el precio en dólares (moneda "
                    + currency + ")");
        }

        BigDecimal price = firstNonNull(
                priceJsonLd(product),
                parsePrice(meta(document, "meta[property=product:price:amount]")),
                parsePrice(meta(document, "meta[itemprop=price]")),
                parsePrice(textOf(document, priceSelectors(url))),
                uniquePrice(document));
        if (price == null || price.signum() <= 0) {
            throw new DomainException("La tienda no publica un precio en dólares para este enlace");
        }

        BigDecimal weight = firstNonNull(
                weightJsonLd(product),
                weightFromText(document.text()));
        if (weight == null) {
            weight = defaultWeightLb;
            log.warn("La tienda no publica el peso de {}; se usa el peso por defecto {} lb",
                    url, defaultWeightLb);
        }
        if (weight.signum() <= 0) {
            throw new DomainException("La tienda publica un peso inválido para este enlace");
        }

        String image = firstNonBlank(imageJsonLd(product),
                meta(document, "meta[property=og:image]"),
                attrOf(document, "#landingImage", "data-old-hires"),
                attrOf(document, "#landingImage", "src"),
                attrOf(document, "#imgTagWrapperId img", "src"),
                attrOf(document, "#icImg", "src"));

        return new StoreOffer(storeName(url), name,
                url, absoluteImage(image), price.setScale(2, RoundingMode.HALF_UP),
                weight.setScale(2, RoundingMode.HALF_UP));
    }

    private String storeName(String url) {
        String host = URI.create(url).getHost();
        String normalized = host == null ? "" : host.toLowerCase(Locale.ROOT);
        if (normalized.contains("amazon.")) {
            return "Amazon US";
        }
        if (normalized.contains("ebay.")) {
            return "eBay US";
        }
        if (normalized.contains("walmart.")) {
            return "Walmart US";
        }
        return host == null || host.isBlank() ? "Tienda" : host;
    }

    private String[] priceSelectors(String url) {
        String host = URI.create(url).getHost();
        String normalized = host == null ? "" : host.toLowerCase(Locale.ROOT);
        if (normalized.contains("amazon.")) {
            return new String[]{
                    "#corePrice_feature_div .a-offscreen",
                    "#corePriceDisplay_desktop_feature_div .a-offscreen",
                    "#priceblock_ourprice", "#priceblock_dealprice",
                    "span.a-price span.a-offscreen"};
        }
        if (normalized.contains("ebay.")) {
            return new String[]{".x-price-primary span.ux-textspans", "#prcIsum"};
        }
        if (normalized.contains("walmart.")) {
            return new String[]{"div[data-testid=price-wrap] span", "[itemprop=price]"};
        }
        return new String[]{".price", ".product-price", "[itemprop=price]"};
    }

    private JsonNode productJsonLd(Document document) {
        for (Element script : document.select("script[type=application/ld+json]")) {
            String json = script.data();
            if (json == null || json.isBlank()) {
                continue;
            }
            try {
                JsonNode found = findProduct(mapper.readTree(json));
                if (found != null) {
                    return found;
                }
            } catch (RuntimeException ex) {
                log.debug("JSON-LD ilegible: {}", ex.getMessage());
            }
        }
        return null;
    }

    private JsonNode findProduct(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                JsonNode found = findProduct(child);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        if (!node.isObject()) {
            return null;
        }
        JsonNode type = node.get("@type");
        if (type != null) {
            if (type.isArray()) {
                for (JsonNode value : type) {
                    if ("Product".equalsIgnoreCase(value.asText())) {
                        return node;
                    }
                }
            } else if ("Product".equalsIgnoreCase(type.asText())) {
                return node;
            }
        }
        JsonNode graph = node.get("@graph");
        return graph == null ? null : findProduct(graph);
    }

    private BigDecimal priceJsonLd(JsonNode product) {
        if (product == null) {
            return null;
        }
        BigDecimal direct = parsePrice(text(product.get("price")));
        return direct != null ? direct : priceFromOffers(product.get("offers"));
    }

    private BigDecimal priceFromOffers(JsonNode offers) {
        if (offers == null) {
            return null;
        }
        if (offers.isArray()) {
            for (JsonNode offer : offers) {
                BigDecimal price = priceFromOffers(offer);
                if (price != null) {
                    return price;
                }
            }
            return null;
        }
        if (!offers.isObject()) {
            return null;
        }
        BigDecimal price = parsePrice(text(offers.get("price")));
        if (price == null) {
            price = parsePrice(text(offers.get("lowPrice")));
        }
        return price != null ? price : priceFromOffers(offers.get("offers"));
    }

    private String currencyJsonLd(JsonNode product) {
        if (product == null) {
            return null;
        }
        JsonNode offers = product.get("offers");
        JsonNode node = offers;
        while (node != null && node.isArray() && !node.isEmpty()) {
            node = node.get(0);
        }
        if (node != null && node.isObject()) {
            JsonNode nested = node.get("offers");
            if (nested != null) {
                node = nested.isArray() && !nested.isEmpty() ? nested.get(0) : nested;
            }
            return firstNonBlank(text(node.get("priceCurrency")),
                    text(product.get("priceCurrency")));
        }
        return text(product.get("priceCurrency"));
    }

    private BigDecimal weightJsonLd(JsonNode product) {
        if (product == null) {
            return null;
        }
        BigDecimal direct = weightFromNode(product.get("weight"));
        if (direct != null) {
            return direct;
        }
        JsonNode properties = product.get("additionalProperty");
        if (properties != null && properties.isArray()) {
            for (JsonNode property : properties) {
                String name = text(property.get("name"));
                if (name != null && name.toLowerCase(Locale.ROOT).contains("weight")) {
                    BigDecimal value = weightFromNode(property);
                    if (value != null) {
                        return value;
                    }
                }
            }
        }
        return weightFromNode(product.get("hasMeasurement"));
    }

    private BigDecimal weightFromNode(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isArray() && !node.isEmpty()) {
            return weightFromNode(node.get(0));
        }
        if (node.isObject()) {
            String value = text(node.get("value"));
            String unit = firstNonBlank(text(node.get("unitText")), unitName(text(node.get("unitCode"))));
            return toPounds(value, unit);
        }
        return weightFromText(text(node));
    }

    private BigDecimal weightFromText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher matcher = WEIGHT.matcher(text);
        if (!matcher.find()) {
            matcher = ANY_WEIGHT.matcher(text);
            if (!matcher.find()) {
                return null;
            }
        }
        return toPounds(matcher.group(1), matcher.group(2));
    }

    private BigDecimal toPounds(String value, String unit) {
        if (value == null || unit == null) {
            return null;
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(value.trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            return null;
        }
        String normalized = unit.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("lb") || normalized.startsWith("pound") || normalized.equals("lbr")) {
            return amount;
        }
        if (normalized.startsWith("oz") || normalized.startsWith("ounce") || normalized.equals("onzl")) {
            return amount.divide(new BigDecimal("16"), 4, RoundingMode.HALF_UP);
        }
        if (normalized.startsWith("kg") || normalized.startsWith("kilogram") || normalized.equals("kgm")) {
            return amount.multiply(new BigDecimal("2.20462262"));
        }
        if (normalized.startsWith("g") || normalized.startsWith("gram") || normalized.equals("grm")) {
            return amount.divide(new BigDecimal("1000"), 6, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("2.20462262"));
        }
        return null;
    }

    private String unitName(String unitCode) {
        if (unitCode == null) {
            return null;
        }
        return switch (unitCode.toUpperCase(Locale.ROOT)) {
            case "LBR" -> "lb";
            case "ONZ" -> "oz";
            case "KGM" -> "kg";
            case "GRM" -> "g";
            default -> unitCode;
        };
    }

    private String imageJsonLd(JsonNode product) {
        if (product == null) {
            return null;
        }
        JsonNode image = product.get("image");
        if (image == null) {
            return null;
        }
        if (image.isArray() && !image.isEmpty()) {
            image = image.get(0);
        }
        if (image.isObject()) {
            return firstNonBlank(text(image.get("url")), text(image.get("contentUrl")));
        }
        return text(image);
    }

    private BigDecimal uniquePrice(Document document) {
        Set<String> values = new LinkedHashSet<>();
        Matcher matcher = ANY_PRICE.matcher(document.text());
        while (matcher.find()) {
            values.add(matcher.group(1));
        }
        if (values.size() != 1) {
            return null;
        }
        return parsePrice(values.iterator().next());
    }

    private BigDecimal parsePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.replaceAll("[^0-9.,]", "");
        if (value.isBlank() || value.equals(".") || value.equals(",")) {
            return null;
        }
        if (value.contains(",") && value.contains(".")) {
            value = value.replace(",", "");
        } else if (value.contains(",")) {
            value = value.matches("\\d{1,3}(,\\d{3})+") ? value.replace(",", "") : value.replace(',', '.');
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String textOf(Document document, String... selectors) {
        for (String selector : selectors) {
            Element element = document.selectFirst(selector);
            if (element != null && !element.text().isBlank()) {
                return element.text().trim();
            }
        }
        return null;
    }

    private String meta(Document document, String selector) {
        Element element = document.selectFirst(selector);
        if (element == null) {
            return null;
        }
        String content = element.attr("content");
        return content.isBlank() ? null : content.trim();
    }

    private String attrOf(Document document, String selector, String attribute) {
        Element element = document.selectFirst(selector);
        if (element == null) {
            return null;
        }
        String value = element.attr(attribute);
        return value.isBlank() ? null : value.trim();
    }

    private String absoluteImage(String image) {
        if (image == null) {
            return null;
        }
        return image.startsWith("//") ? "https:" + image : image;
    }

    private String trimStoreSuffix(String title) {
        if (title == null || title.isBlank()) {
            return null;
        }
        String clean = title.replaceAll("(?i)\\s*[|\\-–]\\s*(Amazon\\.com|eBay|Walmart\\.com).*$", "");
        clean = clean.replaceAll("(?i)\\s*:\\s*Amazon\\.com.*$", "");
        return clean.isBlank() ? null : clean.trim();
    }

    private String slug(String url) {
        String clean = url.replaceAll("[?#].*$", "");
        String slug = clean.substring(clean.lastIndexOf('/') + 1)
                .replaceAll("\\.[a-zA-Z]{2,5}$", "")
                .replace('-', ' ').replace('_', ' ');
        return slug.isBlank() ? null : slug;
    }

    private static String text(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.isArray() ? (node.isEmpty() ? null : node.get(0).asText()) : node.asText();
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private static <T> T firstNonNull(T... values) {
        for (T value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }
}
