import javax.swing.*;
import javax.swing.text.DefaultCaret;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

public class JavaChatbotGUI extends JFrame {
    private static final String TRAINING_STORE = "faq_store.ser";

    private JTextArea chatArea;
    private JTextField inputField;
    private JButton sendButton;
    private JButton trainButton;
    private Map<String, String> faqMap; // question -> answer

    public JavaChatbotGUI() {
        super("AI Chatbot — GUI");
        faqMap = new HashMap<>();
        loadTrainingData();
        if (faqMap.isEmpty()) {
            seedDefaultFAQs();
        }
        initComponents();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(700, 500);
        setLocationRelativeTo(null);
        setVisible(true);
    }

    private void initComponents() {
        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        JScrollPane scrollPane = new JScrollPane(chatArea);

        DefaultCaret caret = (DefaultCaret) chatArea.getCaret();
        caret.setUpdatePolicy(DefaultCaret.ALWAYS_UPDATE);

        inputField = new JTextField();
        sendButton = new JButton("Send");
        trainButton = new JButton("Train (Add Q/A)");

        JPanel bottom = new JPanel(new BorderLayout(6, 6));
        bottom.add(inputField, BorderLayout.CENTER);

        JPanel rightButtons = new JPanel(new GridLayout(1, 2, 6, 6));
        rightButtons.add(sendButton);
        rightButtons.add(trainButton);
        bottom.add(rightButtons, BorderLayout.EAST);

        setLayout(new BorderLayout(6, 6));
        add(scrollPane, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);

        sendButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                handleUserInput();
            }
        });

        inputField.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                handleUserInput();
            }
        });

        trainButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openTrainDialog();
            }
        });

        appendBotText("Hi! I'm your Java chatbot. Ask me questions or click 'Train' to add Q/A.");
    }

    private void handleUserInput() {
        String text = inputField.getText().trim();
        if (text.isEmpty()) return;
        appendUserText(text);
        inputField.setText("");

        // Get response (immediately)
        String response = getResponse(text);

        // Simulate a small thinking delay using SwingUtilities.invokeLater — keep UI responsive
        SwingUtilities.invokeLater(() -> appendBotText(response));
    }

    private void appendUserText(String text) {
        chatArea.append("You: " + text + "\n");
    }

    private void appendBotText(String text) {
        chatArea.append("Bot: " + text + "\n\n");
    }

    // --------------------- Simple NLP helpers ---------------------
    private String normalize(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9\\s]", " ").replaceAll("\\s+", " ").trim();
    }

    private List<String> tokenize(String s) {
        String normalized = normalize(s);
        if (normalized.isEmpty()) return Collections.emptyList();
        String[] parts = normalized.split("\\s+");
        // remove common stopwords (tiny set)
        Set<String> stop = new HashSet<>(Arrays.asList("the", "is", "in", "at", "a", "an", "to", "for", "on", "of", "and", "i", "you", "me", "my", "how", "what", "why", "can"));
        return Arrays.stream(parts)
                .filter(tok -> !stop.contains(tok))
                .collect(Collectors.toList());
    }

    private Set<String> tokenSet(String s) {
        return new HashSet<>(tokenize(s));
    }

    // Jaccard similarity between two sets of tokens
    private double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) return 1.0;
        Set<String> inter = new HashSet<>(a);
        inter.retainAll(b);
        Set<String> uni = new HashSet<>(a);
        uni.addAll(b);
        return (double) inter.size() / (double) uni.size();
    }

    // --------------------- Response logic ---------------------
    private String getResponse(String userText) {
        // 1) Exact match (case-insensitive)
        for (String q : faqMap.keySet()) {
            if (normalize(q).equals(normalize(userText))) {
                return faqMap.get(q);
            }
        }

        // 2) Keyword / rule-based quick replies
        String nt = normalize(userText);
        if (nt.contains("hello") || nt.contains("hi") || nt.contains("hey")) {
            return "Hello! How can I help you today?";
        }
        if (nt.contains("thank")) {
            return "You're welcome! Anything else I can do?";
        }
        if (nt.contains("bye") || nt.contains("exit") || nt.contains("quit")) {
            return "Goodbye! Have a great day 🙂";
        }

        // 3) Fuzzy matching using Jaccard similarity with stored FAQs
        Set<String> userTokens = tokenSet(userText);
        double bestScore = 0.0;
        String bestQ = null;
        for (String q : faqMap.keySet()) {
            double score = jaccard(userTokens, tokenSet(q));
            if (score > bestScore) {
                bestScore = score;
                bestQ = q;
            }
        }

        // Threshold chosen conservatively; 0.3 works for short queries in this simple setup
        if (bestScore >= 0.30 && bestQ != null) {
            return faqMap.get(bestQ) + "\n\n(I'm matching your question to: \"" + bestQ + "\" — score=" + String.format("%.2f", bestScore) + ")";
        }

        // 4) If nothing found, offer fallback and an option for the user to teach the bot
        return "Sorry, I don't know that yet. You can teach me by clicking 'Train (Add Q/A)' and entering a suitable answer.";
    }

    // --------------------- Training data persistence ---------------------
    @SuppressWarnings("unchecked")
    private void loadTrainingData() {
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(TRAINING_STORE))) {
            Object obj = ois.readObject();
            if (obj instanceof Map) {
                faqMap = (Map<String, String>) obj;
                System.out.println("Loaded training data (" + faqMap.size() + " entries)");
            }
        } catch (IOException | ClassNotFoundException e) {
            // no saved file — that's fine
            System.out.println("No existing training store found — starting with defaults.");
            faqMap = new HashMap<>();
        }
    }

    private void saveTrainingData() {
        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(TRAINING_STORE))) {
            oos.writeObject(faqMap);
            System.out.println("Saved training data (" + faqMap.size() + " entries)");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void openTrainDialog() {
        JPanel panel = new JPanel(new GridLayout(4, 1, 6, 6));
        JTextField qField = new JTextField();
        JTextArea aArea = new JTextArea(6, 30);
        aArea.setLineWrap(true);
        aArea.setWrapStyleWord(true);
        panel.add(new JLabel("Question (what user will ask):"));
        panel.add(qField);
        panel.add(new JLabel("Answer (what bot should reply):"));
        panel.add(new JScrollPane(aArea));

        int result = JOptionPane.showConfirmDialog(this, panel, "Train chatbot — add Q/A", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result == JOptionPane.OK_OPTION) {
            String q = qField.getText().trim();
            String a = aArea.getText().trim();
            if (!q.isEmpty() && !a.isEmpty()) {
                faqMap.put(q, a);
                saveTrainingData();
                appendBotText("Thanks — I learned a new response for: \"" + q + "\"");
            } else {
                JOptionPane.showMessageDialog(this, "Both question and answer must be non-empty.", "Invalid input", JOptionPane.WARNING_MESSAGE);
            }
        }
    }

    private void seedDefaultFAQs() {
        faqMap.put("What is your name?", "I am a Java chatbot created for demonstration purposes.");
        faqMap.put("How do I save the conversation?", "This demo doesn't auto-export chats, but you can copy text from the chat area. You may extend the code to write to a file.");
        faqMap.put("What languages do you support?", "I understand English. You can train me with more phrases by clicking 'Train (Add Q/A)'.");
        faqMap.put("How to create a chatbot?", "Start with a simple rule-based approach, add NLP preprocessing, and then optionally integrate an ML model for intent classification.");
        faqMap.put("How to deploy this bot on the web?", "You could create a small web server (e.g., Spring Boot) and expose a REST or WebSocket endpoint, then build a web UI that talks to it.");
        saveTrainingData();
    }

    // --------------------- Main ---------------------
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new JavaChatbotGUI());
    }
}
