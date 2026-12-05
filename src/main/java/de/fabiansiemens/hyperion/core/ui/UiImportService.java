package de.fabiansiemens.hyperion.core.ui;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import javax.xml.transform.stream.StreamSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.ls.DOMImplementationLS;
import org.w3c.dom.ls.LSInput;
import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

import de.fabiansiemens.hyperion.core.exceptions.UiParseException;
import de.fabiansiemens.hyperion.core.resources.ResourceResolver;
import de.fabiansiemens.hyperion.core.util.Arguments;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.selections.SelectOption;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.exceptions.ParsingException;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.data.DataObject;

@Slf4j
@Service
public class UiImportService {
	
	@Value("${ui.panels.root}")
	private String xmlPanelsRoot;
	
	@Value("${ui.buttons.root}")
	private String xmlButtonsRoot;
	
	@Value("${ui.selects.root}")
	private String xmlSelectRoot;
	
	@Value("${ui.modals.root}")
	private String xmlModalRoot;
	
	@Value("${ui.embeds.root}")
	private String xmlEmbedRoot;
	
	@Value("${ui.panels.schema}")
	private String panelSchemaFile;
	
	@Value("${ui.buttons.schema}")
	private String buttonsSchemaFile;
	
	@Value("${ui.modals.schema}")
	private String modalSchemaFile;
	
	@Value("${ui.selects.schema}")
	private String selectSchemaFile;
	
	/** Pseudo URI scheme for schemas, so that relative xs:include paths resolve against the classpath. */
	private static final String SCHEMA_URI_PREFIX = "classpath:/";
	
	private final XmlParseService parseService;
	private final ResourceResolver resourceResolver;
	private final Map<String, Schema> schemaCache = new ConcurrentHashMap<>();
	
	public UiImportService(XmlParseService parseService, ResourceResolver resourceResolver) {
		this.parseService = parseService;
		this.resourceResolver = resourceResolver;
	}
	
	public String previewButtonId(String xmlPath) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, buttonsSchemaFile);
		return base.getAttribute("id");
	}
	
	public String previewPanelId(String xmlPath) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, panelSchemaFile);
		return base.getAttribute("id");
	}
	
	public String previewModalId(String xmlPath) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, modalSchemaFile);
		return base.getAttribute("id");
	}
	
	public String previewSelectId(String xmlPath) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, selectSchemaFile);
		return base.getAttribute("id");
	}
	
	public Button importButton(String xmlPath, Arguments args, Guild guild) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, buttonsSchemaFile);
		return parseService.parseButton(base, args, guild);
	}
	
	public Container importPanel(String xmlPath, Arguments args, Guild guild) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, panelSchemaFile);
		return parseService.parseContainer(base, args, guild);
	}

	public StringSelectMenu importStringSelect(String xmlPath, Arguments args, Guild guild, Collection<SelectOption> options, SelectOption[] defaultOptions) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, selectSchemaFile);
		return parseService.parseStringSelect(base, args, guild, options, defaultOptions);
	}
	
	//TODO figure out, how selectOptions for different selectMenus inside modal are handeled
	public Modal importModal(String xmlPath, Arguments args, Guild guild) throws UiParseException {
		Element base = loadXmlBaseElement(xmlPath, modalSchemaFile);
		return parseService.parseModal(base, args, guild);
	}

	public EmbedBuilder parseEmbedJson(String dataPath) throws IOException {
		Resource resource = resourceResolver.resolve(xmlEmbedRoot + dataPath);
		
		if(!resource.exists())
			throw new IOException("Embed Data File '" + xmlEmbedRoot + dataPath + "' not found.");

		try(Reader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
			DataObject data = DataObject.fromJson(reader);
			return EmbedBuilder.fromData(data);
		}
		catch (ParsingException | IllegalArgumentException e) {
			IOException ex = new IOException("Could not read EmbedBuilder from JSON Data for path '" + dataPath + "'.");
			ex.initCause(e);
			throw ex;
		}
		
	}
	
	/** Schema file a UI file is validated against at runtime, by its folder; null if unknown. */
	public String schemaFor(String xmlPath) {
		String path = ResourceResolver.normalize(xmlPath);
		if(path.startsWith(ResourceResolver.normalize(xmlPanelsRoot)))
			return panelSchemaFile;
		if(path.startsWith(ResourceResolver.normalize(xmlButtonsRoot)))
			return buttonsSchemaFile;
		if(path.startsWith(ResourceResolver.normalize(xmlModalRoot)))
			return modalSchemaFile;
		if(path.startsWith(ResourceResolver.normalize(xmlSelectRoot)))
			return selectSchemaFile;
		return null;
	}

	/**
	 * Validates a UI file against a schema and collects all problems instead of stopping at the first.
	 * @return problems as "line:column message"; empty if the file is valid
	 */
	public List<String> validate(String xmlPath, String xsdFile) {
		List<String> problems = new ArrayList<>();
		Resource xml = resourceResolver.resolve(xmlPath);
		if(!xml.exists()) {
			problems.add("file not found");
			return problems;
		}
		try {
			Validator validator = schemaOf(xsdFile).newValidator();
			validator.setErrorHandler(new ErrorHandler() {
				@Override public void warning(SAXParseException e) { }
				@Override public void error(SAXParseException e) { problems.add(position(e) + e.getMessage()); }
				@Override public void fatalError(SAXParseException e) throws SAXException { throw e; }
			});
			try(InputStream in = xml.getInputStream()) {
				validator.validate(new StreamSource(in, xml.getDescription()));
			}
		} catch(SAXParseException e) {
			problems.add(position(e) + e.getMessage());
		} catch(Exception e) {
			problems.add(e.getMessage());
		}
		return problems;
	}

	private static String position(SAXParseException e) {
		return e.getLineNumber() + ":" + e.getColumnNumber() + " ";
	}

	private Element loadXmlBaseElement(String xmlFile, String xsdFile) throws UiParseException {
		Document dom;
		try {
			dom = loadAndValidate(xmlFile, xsdFile);
		} catch (Exception e) {
			throw new UiParseException("Failed to parse XML-File (" + xmlFile + ")", e);
		}
		
		return dom.getDocumentElement();
	}
	
	private Document loadAndValidate(String xmlFile, String xsdFile) throws Exception {
		Resource xml = resourceResolver.resolve(xmlFile);
		if(!xml.exists())
			throw new IOException("UI Data File '" + xmlFile + "' not found.");
		
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		dbf.setSchema(schemaOf(xsdFile));
		dbf.setNamespaceAware(true);
		dbf.setValidating(false);
		
		DocumentBuilder db = dbf.newDocumentBuilder();
		Document doc;
		try(InputStream in = xml.getInputStream()) {
			doc = db.parse(in, xml.getDescription());
		}
		doc.getDocumentElement().normalize();
		
		return doc;
	}
	
	/**
	 * Schemas always come from the JAR (they describe what the parser supports) and are compiled once.
	 */
	private Schema schemaOf(String xsdFile) {
		return schemaCache.computeIfAbsent(xsdFile, path -> {
			try {
				SchemaFactory sf = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
				sf.setResourceResolver((type, namespaceURI, publicId, systemId, baseURI) -> resolveSchemaInclude(systemId, baseURI));
				Resource xsd = resourceResolver.resolveClasspath(path);
				try(InputStream in = xsd.getInputStream()) {
					return sf.newSchema(new StreamSource(in, SCHEMA_URI_PREFIX + ResourceResolver.normalize(path)));
				}
			} catch(Exception e) {
				throw new IllegalStateException("Could not load XML schema '" + path + "'", e);
			}
		});
	}
	
	/** Resolves xs:include/xs:import relative to the including schema, again from the JAR. */
	private LSInput resolveSchemaInclude(String systemId, String baseURI) {
		if(systemId == null || baseURI == null || !baseURI.startsWith(SCHEMA_URI_PREFIX))
			return null;
		String resolved = URI.create(baseURI).resolve(systemId).toString();
		Resource include = resourceResolver.resolveClasspath(resolved.substring(SCHEMA_URI_PREFIX.length()));
		try {
			DOMImplementationLS ls = (DOMImplementationLS) DocumentBuilderFactory.newInstance().newDocumentBuilder().getDOMImplementation();
			LSInput input = ls.createLSInput();
			input.setByteStream(include.getInputStream());
			input.setSystemId(resolved);
			input.setBaseURI(resolved);
			return input;
		} catch(Exception e) {
			throw new IllegalStateException("Could not load included XML schema '" + resolved + "'", e);
		}
	}
}
