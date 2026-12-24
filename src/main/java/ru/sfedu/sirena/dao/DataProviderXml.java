package ru.sfedu.sirena.dao;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import ru.sfedu.sirena.model.*;
import ru.sfedu.sirena.utils.Constants;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

public class DataProviderXml implements IDataProvider {
    private static final Logger log = LogManager.getLogger(DataProviderXml.class);

    /**
     * {@inheritDoc}
     */
    public DataProviderXml() {
        initDataSource();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void initDataSource() {
        File file = new File(Constants.XML_FILE_PATH);
        if (file.getParentFile() != null && !file.getParentFile().exists()) {
            file.getParentFile().mkdirs();
        }
        if (!file.exists() || file.length() == 0) {
            try {
                Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
                doc.appendChild(doc.createElement("entities"));
                saveDocument(doc);
            } catch (Exception e) {
                log.error("Ошибка создания XML файла", e);
            }
        }
    }

    /**
     * {@inheritDoc}
     */
    private void saveDocument(Document doc) throws Exception {
        Transformer transformer = TransformerFactory.newInstance().newTransformer();
        transformer.setOutputProperty(OutputKeys.INDENT, "yes");
        transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        transformer.transform(new DOMSource(doc), new StreamResult(new File(Constants.XML_FILE_PATH)));
    }

    /**
     * {@inheritDoc}
     */
    private List<BaseEntity> readAllInternal() {
        List<BaseEntity> list = new ArrayList<>();
        File file = new File(Constants.XML_FILE_PATH);
        if (!file.exists() || file.length() == 0) return list;

        try {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
            NodeList nodes = doc.getElementsByTagName("entity");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element el = (Element) nodes.item(i);
                BaseEntity entity = parseElement(el);
                if (entity != null) {
                    list.add(entity);
                }
            }
        } catch (Exception e) {
            log.error("Ошибка чтения XML", e);
        }
        return list;
    }

    /**
     * {@inheritDoc}
     */
    private BaseEntity parseElement(Element el) {
        String type = el.getAttribute("type");
        long id = Long.parseLong(getTagText(el, "id", "0"));
        switch (type) {
            case "VoiceCommand":
                VoiceCommand c = new VoiceCommand();
                c.setId(id);
                c.setTriggerPhrase(getTagText(el, "triggerPhrase", ""));
                c.setActionPayload(getTagText(el, "actionPayload", ""));
                return c;
            case "GameMacro":
                GameMacro m = new GameMacro();
                m.setId(id);
                m.setMacroName(getTagText(el, "macroName", ""));
                return m;
            case "MacroStep":
                MacroStep s = new MacroStep();
                s.setId(id);
                s.setStepOrder(Integer.parseInt(getTagText(el, "stepOrder", "0")));
                s.setKeySequence(getTagText(el, "keySequence", ""));
                return s;
            case "Reminder":
                Reminder r = new Reminder();
                r.setId(id);
                r.setTaskText(getTagText(el, "taskText", ""));
                r.setTriggerTime(getTagText(el, "triggerTime", ""));
                return r;
            default:
                return null;
        }
    }

    /**
     * {@inheritDoc}
     */
    private String getTagText(Element parent, String tagName, String defaultVal) {
        NodeList nl = parent.getElementsByTagName(tagName);
        if (nl.getLength() > 0 && nl.item(0) != null) {
            return nl.item(0).getTextContent();
        }
        return defaultVal;
    }

    /**
     * {@inheritDoc}
     */
    private void writeAllInternal(List<BaseEntity> list) throws Exception {
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
        Element root = doc.createElement("entities");
        doc.appendChild(root);

        for (BaseEntity e : list) {
            Element entityEl = doc.createElement("entity");
            entityEl.setAttribute("type", e.getClass().getSimpleName());

            addTag(doc, entityEl, "id", String.valueOf(e.getId()));

            if (e instanceof VoiceCommand) {
                VoiceCommand c = (VoiceCommand) e;
                addTag(doc, entityEl, "triggerPhrase", c.getTriggerPhrase());
                addTag(doc, entityEl, "actionPayload", c.getActionPayload());
            } else if (e instanceof GameMacro) {
                addTag(doc, entityEl, "macroName", ((GameMacro) e).getMacroName());
            } else if (e instanceof MacroStep) {
                MacroStep s = (MacroStep) e;
                addTag(doc, entityEl, "stepOrder", String.valueOf(s.getStepOrder()));
                addTag(doc, entityEl, "keySequence", s.getKeySequence());
            } else if (e instanceof Reminder) {
                Reminder r = (Reminder) e;
                addTag(doc, entityEl, "taskText", r.getTaskText());
                addTag(doc, entityEl, "triggerTime", r.getTriggerTime());
            }
            root.appendChild(entityEl);
        }
        saveDocument(doc);
    }

    /**
     * {@inheritDoc}
     */
    private void addTag(Document doc, Element parent, String name, String value) {
        Element tag = doc.createElement(name);
        tag.setTextContent(value != null ? value : "");
        parent.appendChild(tag);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean saveRecord(BaseEntity entity) {
        try {
            List<BaseEntity> all = readAllInternal();
            all.add(entity);
            writeAllInternal(all);
            log.debug("XML: Сохранено id={}", entity.getId());
            return true;
        } catch (Exception e) {
            log.error("Ошибка записи XML", e);
            return false;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean deleteRecord(Long id) {
        try {
            List<BaseEntity> all = readAllInternal();
            boolean removed = all.removeIf(e -> e.getId() != null && e.getId().equals(id));
            if (removed) {
                writeAllInternal(all);
            }
            return removed;
        } catch (Exception e) {
            log.error("Ошибка удаления XML", e);
            return false;
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<BaseEntity> getRecordById(Long id) {
        return readAllInternal().stream()
                .filter(e -> e.getId() != null && e.getId().equals(id))
                .findFirst();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<BaseEntity> getAllRecords() {
        return readAllInternal();
    }
}