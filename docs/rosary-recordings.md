# Publishing a guided Rosary

Open **Prayers & rosary**, choose a mystery set, and select the recording’s language. Read the transcript already on the page. The Scripture reference list at the end is for reading, not narration.

1. Upload the MP3 or M4A (up to 64 MB), then select **Preview recording**. Uploading alone does not make it playable in the app.
2. For synchronized highlighting, open **Sync the transcript to this recording**. Either import local word timings (no cloud speech processing), or explicitly start a chargeable Amazon Transcribe job. For an AWS job use **Check progress** when ready; returning to the same audio and language will reuse the result.
3. Listen to uncertain phrases, especially repeated prayers. Correct the seconds or use the preview playhead, then confirm. **Show all phrases** also lets you check or correct any confident match. All starts must increase and fall within the recording. **Attach reviewed timings** updates the form only.
4. Select **Published** and use the single bottom action, review the change, and confirm. Choose **Draft** instead to keep the last live edition untouched. An edition may be published without timings for ordinary listening; it will not simulate synchronization.
5. In the matching language, play, pause, browse the transcript, and select **Follow audio** to return to the highlighted phrase. Check the first and last mystery and a repeated decade. Audio and transcript revisions are shared by environments with the shared Rosary library enabled; new reader features require the matching API and client release.

### Local word timings

Run whisper.cpp locally on a 16 kHz mono WAV, using a suitable model and the recording’s language:

```sh
whisper-cli -m model.bin -f recording.wav -l en -ojf -sow -ml 1 -of rosary
node scripts/rosary-word-times.mjs rosary.json > words.json
```

Import **words.json** against **the same audio and language**. These are recognition hypotheses, not replacement prayers. The API aligns them to the written transcript; review uncertain results before attaching. Editing the body or replacing the audio invalidates old timings.

### Deployment

The no-charge local import needs only the updated application and existing shared library. The optional AWS button also needs the updated shared-content CloudFormation stack (see its README); it is not installed by an application PR. It uses private S3 input and output, and a deterministic job name per recording and language. No transcription is requested during upload, playback, or ordinary publication.
