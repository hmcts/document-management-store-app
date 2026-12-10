package uk.gov.hmcts.dm.service;

import com.google.common.util.concurrent.SimpleTimeLimiter;
import org.apache.tika.exception.AccessPermissionException;
import org.apache.tika.exception.EncryptedDocumentException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.helpers.DefaultHandler;

import java.io.InputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;


@Service
public class PasswordVerifier {

    private final Logger logger = LoggerFactory.getLogger(PasswordVerifier.class);
    private final SimpleTimeLimiter timeLimiter = SimpleTimeLimiter.create(Executors.newCachedThreadPool());

    public boolean isNotPasswordProtected(MultipartFile multipartFile) {
        if (!multipartFile.isEmpty()) {

            Callable<Boolean> task = () -> {
                try (InputStream inputStream = multipartFile.getInputStream();
                    TikaInputStream tikaInputStream = TikaInputStream.get(inputStream)) {

                    new AutoDetectParser().parse(tikaInputStream,
                            new DefaultHandler(), new Metadata(), new ParseContext());
                    return true;
                } catch (EncryptedDocumentException | AccessPermissionException e) {
                    logger.error("Document is password protected. Failed with error msg {}",
                            e.getMessage());
                    return false;
                } catch (Exception e) {
                    logger.info("Document could not be parsed. Failed with error msg {}",
                            e.getMessage());
                    return true;
                }
            };

            try {
                // 3 seconds timeout
                return Boolean.TRUE.equals(timeLimiter.callWithTimeout(task, 3, TimeUnit.SECONDS));
            } catch (ExecutionException | TimeoutException e) {
                logger.info("Document TimedOut while parsing");
                return true; // If an exception occurs, we assume the file is not password protected
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // Restore the interrupted status
                logger.info("Document Thread was interrupted");
                return true; // If an exception occurs, we assume the file is not password protected
            }
        }
        return true;
    }
}
