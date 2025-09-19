package com.blockchain;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;


public class DocumentVerificationGUI extends JFrame {

    // ======== Block class ========
    static class Block {
        public final int index;
        public final String timestamp;
        public final String docHash;
        public final String prevHash;
        public final String hash; // hash of this block's contents

        public Block(int index, String timestamp, String docHash, String prevHash) {
            this.index = index;
            this.timestamp = timestamp;
            this.docHash = docHash;
            this.prevHash = prevHash;
            this.hash = calculateHash();
        }

        private String calculateHash() {
            String dataToHash = index + "|" + timestamp + "|" + docHash + "|" + prevHash;
            return sha256(dataToHash.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public String toString() {
            return "Index: " + index + "\n" +
                   "Timestamp: " + timestamp + "\n" +
                   "Document Hash: " + docHash + "\n" +
                   "Previous Hash: " + prevHash + "\n" +
                   "Current Hash: " + hash + "\n";
        }
    }

    // ======== Blockchain class ========
    static class Blockchain {
        private final List<Block> chain = new ArrayList<>();

        public Blockchain() {
            // Create genesis if starting fresh
            if (chain.isEmpty()) {
                chain.add(createGenesisBlock());
            }
        }

        public int size() { return chain.size(); }
        public Block get(int i) { return chain.get(i); }
        public List<Block> getAll() { return chain; }

        private Block createGenesisBlock() {
            return new Block(0, now(), "GENESIS", "0");
        }

        public Block getLatestBlock() { return chain.get(chain.size() - 1); }

        public Block addDocumentHash(String docHash) {
            Block latest = getLatestBlock();
            Block newBlock = new Block(chain.size(), now(), docHash, latest.hash);
            chain.add(newBlock);
            return newBlock;
        }

        public boolean containsDocHash(String docHash) {
            for (Block b : chain) {
                if (b.docHash.equalsIgnoreCase(docHash)) return true;
            }
            return false;
        }

        public boolean isValid() {
            // Genesis expectations
            if (chain.isEmpty()) return false;
            Block genesis = chain.get(0);
            if (genesis.index != 0 || !"0".equals(genesis.prevHash)) return false;
            if (!genesis.hash.equals(sha256((genesis.index + "|" + genesis.timestamp + "|" + genesis.docHash + "|" + genesis.prevHash).getBytes(StandardCharsets.UTF_8))))
                return false;

            // Link and hash validation
            for (int i = 1; i < chain.size(); i++) {
                Block prev = chain.get(i - 1);
                Block curr = chain.get(i);
                // Check linkage
                if (!curr.prevHash.equals(prev.hash)) return false;
                // Recompute current hash and compare
                String recomputed = sha256((curr.index + "|" + curr.timestamp + "|" + curr.docHash + "|" + curr.prevHash).getBytes(StandardCharsets.UTF_8));
                if (!curr.hash.equals(recomputed)) return false;
            }
            return true;
        }

        private static String now() {
            return new SimpleDateFormat("dd-MM-yyyy HH:mm:ss").format(new Date());
        }
    }

    // ======== ChainStorage (simple text persistence) ========
    static class ChainStorage {
        private final String path;
        public ChainStorage(String path) { this.path = path; }

        public void save(Blockchain bc) throws IOException {
            try (BufferedWriter bw = Files.newBufferedWriter(Paths.get(path), StandardCharsets.UTF_8)) {
                for (Block b : bc.getAll()) {
                    // index\t timestamp\t docHash\t prevHash\t hash\n
                    bw.write(b.index + "\t" + b.timestamp + "\t" + b.docHash + "\t" + b.prevHash + "\t" + b.hash);
                    bw.newLine();
                }
            }
        }

        public Blockchain loadOrCreate() throws IOException {
            File f = new File(path);
            if (!f.exists()) {
                return new Blockchain();
            }
            List<String> lines = Files.readAllLines(Paths.get(path), StandardCharsets.UTF_8);
            Blockchain bc = new Blockchain();
            // reset and rebuild: replace genesis created by constructor
            bc.getAll().clear();

            int lineNo = 0;
            for (String line : lines) {
                lineNo++;
                if (line.trim().isEmpty()) continue;
                String[] parts = line.split("\t");
                if (parts.length != 5) throw new IOException("Corrupt chain file at line " + lineNo);
                int index = Integer.parseInt(parts[0]);
                String timestamp = parts[1];
                String docHash = parts[2];
                String prevHash = parts[3];
                // Ignore stored hash and recompute to protect integrity of file edits
                Block b = new Block(index, timestamp, docHash, prevHash);
                // Cross-check stored hash: parts[4]
                if (!b.hash.equals(parts[4])) throw new IOException("Hash mismatch at line " + lineNo);
                bc.getAll().add(b);
            }
            // If file was empty, create genesis
            if (bc.size() == 0) bc.getAll().add(new Block(0, new SimpleDateFormat("dd-MM-yyyy HH:mm:ss").format(new Date()), "GENESIS", "0"));

            if (!bc.isValid()) throw new IOException("Loaded chain failed validation");
            return bc;
        }
    }

    // ======== Utility: SHA-256 ========
    static String sha256(byte[] input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(input);
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static String fileSha256(File file) throws IOException {
        try (InputStream is = new BufferedInputStream(new FileInputStream(file))) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            int read;
            while ((read = is.read(buf)) != -1) {
                digest.update(buf, 0, read);
            }
            byte[] hash = digest.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception ex) {
            throw new IOException("Failed to hash file: " + ex.getMessage(), ex);
        }
    }

    // ======== UI Components ========
    private final JTextArea chainArea = new JTextArea(16, 80);
    private final JButton addBtn = new JButton("Add Document");
    private final JButton verifyBtn = new JButton("Verify Document");
    private final JButton viewBtn = new JButton("View Blockchain");
    private final JButton saveBtn = new JButton("Save");
    private final JButton reloadBtn = new JButton("Reload");
    private final JLabel statusLabel = new JLabel("Ready");

    private Blockchain blockchain;
    private final ChainStorage storage = new ChainStorage("blockchain.db");

    public DocumentVerificationGUI() {
        super("Blockchain Document Verification – PBL-I");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(12, 12));

        // Load or create chain
        try {
            blockchain = storage.loadOrCreate();
            status("Blockchain loaded. Blocks: " + blockchain.size());
        } catch (IOException ex) {
            blockchain = new Blockchain();
            status("Started new blockchain (load failed): " + ex.getMessage());
        }

        // Top panel with buttons
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 8));
        top.setBorder(new EmptyBorder(10, 10, 0, 10));
        top.add(addBtn);
        top.add(verifyBtn);
        top.add(viewBtn);
        top.add(saveBtn);
        top.add(reloadBtn);
        add(top, BorderLayout.NORTH);

        // Center area to show chain
        chainArea.setEditable(false);
        chainArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(chainArea);
        scroll.setBorder(new EmptyBorder(0, 10, 10, 10));
        add(scroll, BorderLayout.CENTER);

        // Status bar
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBorder(new EmptyBorder(0, 10, 10, 10));
        statusBar.add(statusLabel, BorderLayout.WEST);
        add(statusBar, BorderLayout.SOUTH);

        // Actions
        addBtn.addActionListener(this::onAddDocument);
        verifyBtn.addActionListener(this::onVerifyDocument);
        viewBtn.addActionListener(e -> renderChain());
        saveBtn.addActionListener(e -> doSave());
        reloadBtn.addActionListener(e -> doReload());

        pack();
        setLocationRelativeTo(null);
    }

    private void onAddDocument(ActionEvent e) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select document to add");
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            try {
                String hash = fileSha256(file);
                Block b = blockchain.addDocumentHash(hash);
                status("Added block #" + b.index);
                JOptionPane.showMessageDialog(this,
                        "Document added to blockchain as block #" + b.index + "\nHash: " + hash,
                        "Success", JOptionPane.INFORMATION_MESSAGE);
                renderChain();
            } catch (IOException ex) {
                error("Failed to add: " + ex.getMessage());
            }
        }
    }

    private void onVerifyDocument(ActionEvent e) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select document to verify");
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            try {
                String hash = fileSha256(file);
                boolean exists = blockchain.containsDocHash(hash);
                if (exists) {
                    JOptionPane.showMessageDialog(this,
                            "✅ Document is VALID.\nHash found in blockchain:\n" + hash,
                            "Verification Result", JOptionPane.INFORMATION_MESSAGE);
                    status("Verification: VALID");
                } else {
                    JOptionPane.showMessageDialog(this,
                            "❌ Document is TAMPERED or NOT REGISTERED.\nHash not found:\n" + hash,
                            "Verification Result", JOptionPane.WARNING_MESSAGE);
                    status("Verification: NOT FOUND");
                }
            } catch (IOException ex) {
                error("Failed to verify: " + ex.getMessage());
            }
        }
    }

    private void renderChain() {
        StringBuilder sb = new StringBuilder();
        sb.append("==== BLOCKCHAIN (" + blockchain.size() + " blocks) ====\n");
        sb.append("Valid: ").append(blockchain.isValid()).append("\n\n");
        for (Block b : blockchain.getAll()) {
            sb.append(b.toString()).append("\n");
        }
        chainArea.setText(sb.toString());
        chainArea.setCaretPosition(0);
    }

    private void doSave() {
        try {
            storage.save(blockchain);
            status("Blockchain saved to blockchain.db");
        } catch (IOException ex) {
            error("Save failed: " + ex.getMessage());
        }
    }

    private void doReload() {
        try {
            blockchain = storage.loadOrCreate();
            status("Reloaded blockchain. Blocks: " + blockchain.size());
            renderChain();
        } catch (IOException ex) {
            error("Reload failed: " + ex.getMessage());
        }
    }

    private void status(String msg) { statusLabel.setText(msg); }
    private void error(String msg) {
        status("Error: " + msg);
        JOptionPane.showMessageDialog(this, msg, "Error", JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new DocumentVerificationGUI().setVisible(true));
    }
}

