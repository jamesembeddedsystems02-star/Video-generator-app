import os, subprocess, math, json, textwrap
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import numpy as np
import soundfile as sf
import pyloudnorm as pyln
from kokoro_onnx import Kokoro
os.environ["OMP_NUM_THREADS"]="2"
OUT=Path("cybersecurity-output"); OUT.mkdir(exist_ok=True)
W,H=1920,1080
BG="#0b1727"; PANEL="#142a40"; WHITE="#eef4ff"; MUTED="#a5b6ca"; BLUE="#60a5fa"; PURPLE="#a78bfa"; GREEN="#34d399"; AMBER="#fbbf24"; RED="#fb7185"
FONT="/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"; BOLD="/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
def f(n,b=False): return ImageFont.truetype(BOLD if b else FONT,n)
# title, left configuration, right engineering implication, narration
SCENES=[
("Why vehicle cybersecurity?",["Asset: vehicle-speed message","Threat: unauthorized modification","Goal: trustworthy data"],["Threat analysis → security goal","Security goal → mechanism","Mechanism → test evidence"],"A vehicle can receive an electrically valid message that is not authentic. Automotive cybersecurity protects electronic control units, communication networks and software. Begin with threat analysis and risk assessment, not with a cryptographic algorithm."),
("Training example",["Powertrain ECU → receiver ECU","4-byte authentic speed payload","CAN FD network"],["AES-128 CMAC","Freshness management","Illustrative values only"],"Our example protects a four byte vehicle speed payload sent from a powertrain controller to another controller on a C A N F D network. These configuration values are for training, not universal production requirements."),
("Configuration prerequisites",["Import system description / ECU extract","Load matching BSW module definitions","Resolve ECU and network references"],["Configure bottom-up","Generate and validate references","Use vendor-supported versions"],"Start by importing the system description, electronic control unit extract and matching basic software module definitions. Confirm that the configuration tool, communication stack and cryptographic driver use compatible versions."),
("Crypto Driver",["CryptoDriverObject","Supported primitive: AES-CMAC","Software or HSM implementation"],["Allocate driver object","Confirm supported service","Check execution time"],"Create a crypto driver object that supports message authentication. Map the object to the approved software implementation or hardware security module. Verify that the underlying implementation supports the required algorithm and processing mode."),
("Crypto keys and key elements",["CryptoKeyElementId: configured ID","CryptoKeyElementSize: 16 bytes","Format: supported binary octets"],["AES-128 key material","Protected provisioning","Never embed production secrets"],"Define a key element identifier, a sixteen byte A E S one hundred twenty eight key and the supported binary format. Configure the authorized provisioning process. Production secrets must not be stored in generated source code."),
("Key access and lifecycle",["CryptoKeyElementReadAccess","CryptoKeyElementWriteAccess","CryptoKeyElementPersist"],["Restrict unauthorized reads","Validate key before use","Secure storage per policy"],"Configure key read and write access according to the security policy and driver capability. Persistence must match the protected storage design. Key validity, provisioning and recovery must be handled explicitly."),
("Crypto Interface — CryIf",["CryIfChannel","Channel → CryptoDriverObject","CryIfKey → driver key"],["Route job to correct driver","Maintain consistent references","Avoid key-ID mismatches"],"The Crypto Interface routes jobs to the configured crypto driver object. Create the channel and map the interface key to the corresponding driver key. Check that every reference resolves to the intended target."),
("CSM primitives",["MAC generation primitive","MAC verification primitive","Algorithm: AES / CMAC"],["Full CMAC: 128 bits","Separate Tx and Rx services","Truncation configured in SecOC"],"In the Crypto Service Manager, create separate message authentication generation and verification primitives using A E S C M A C. The full authenticator is sixteen bytes. The transmitted truncation is configured for secure communication."),
("CSM jobs",["CsmJobId","CsmJobPrimitiveRef","CsmJobKeyRef / CsmJobQueueRef"],["Tx MAC generation job","Rx MAC verification job","Configure priority and processing"],"Create separate transmit and receive jobs. Each job references its primitive, key and queue. Configure unique identifiers, priority and the supported processing mode. Both sides must reference the correct keys."),
("CSM scheduling",["Synchronous or asynchronous","Queue depth: 4 (example)","Callback and main-function setup"],["Measure worst-case latency","Handle concurrent requests","Define overload behavior"],"Use synchronous processing only if it fits the timing budget. With asynchronous processing, configure the relevant callbacks and cyclic processing. A queue depth of four is an illustrative starting point, not a sizing rule."),
("SecOC Tx and Rx",["Tx processing entry","Rx processing entry","Authentication job references"],["Authentic I-PDU ↔ secured I-PDU","Assign matching network mappings","Receiver checks verification policy"],"Configure Secure Onboard Communication, or Sec O C. Create transmit and receive processing entries for the protected message. Reference the matching C S M authentication generation and verification jobs."),
("SecOC data identifier",["SecOCDataId: 0x1001","Agreed sender / receiver value","Not the CAN frame ID"],["Authenticates message context","Unique according to system design","Verify both ECU configurations"],"Configure a data identifier of hexadecimal one zero zero one for this training example. The sender and receiver must agree. This identifier is distinct from the network frame identifier and provides authenticated message context."),
("Freshness configuration",["SecOCFreshnessValueId","SecOCFreshnessValueLength: 64","SecOCFreshnessValueTruncLength: 16"],["Full freshness value: 64 bits","Transmitted freshness: 16 bits","Synchronization per FVM design"],"Connect the freshness management implementation through the configured freshness value identifier. For this example, use a sixty four bit full freshness value and transmit sixteen freshness bits. Real lengths must be selected through risk analysis."),
("Authentication length",["SecOCAuthInfoTruncLength: 32","Full AES-CMAC output: 128 bits","Transmitted MAC: 4 bytes"],["Evaluate forgery risk","Account for message rate","Choose an approved profile"],"Configure a thirty two bit transmitted authenticator for illustration. The complete A E S C M A C result is one hundred twenty eight bits. Truncation trades bandwidth for security margin and must be justified by the system security design."),
("Protected CAN FD payload",["4 B authentic payload","2 B truncated freshness","4 B truncated MAC"],["10 B secured I-PDU","12 B CAN FD frame","2 B configured network padding"],"For the combined format with no optional header, four payload bytes plus two freshness bytes plus four authenticator bytes gives a ten byte secured message. A twelve byte C A N F D frame can carry it with two padding bytes, configured consistently at the network layer."),
("Transmit authentication",["Data ID + authentic I-PDU + full FV","CSM → CryIf → Crypto Driver","SecOC constructs secured I-PDU"],["Compute authentication tag","Truncate according to profile","Transmit via PduR and CanIf"],"At runtime, Sec O C forms the authenticated input from the data identifier, authentic payload and full freshness value. The configured C S M job passes the request through the crypto interface to the driver. The secured message is then assembled."),
("Receive verification",["Receive secured I-PDU","Reconstruct freshness value","Verify MAC with configured job"],["Valid: deliver trusted payload","Invalid: apply rejection policy","Report configured security events"],"At reception, reconstruct the freshness value and verify the authenticator using the configured job. Deliver the payload only when the applicable verification policy allows it. Invalid data must not be treated as trusted."),
("What SecOC does not do",["Authenticity","Integrity","Replay protection with correct freshness"],["No payload encryption","No availability guarantee","Separate confidentiality mechanisms"],"Sec O C provides authenticity, integrity and replay protection when freshness is managed correctly. It does not encrypt the payload and does not guarantee availability. Other security mechanisms are needed for confidentiality and resilience."),
("PduR routing",["COM → PduR → SecOC","SecOC → PduR → CanIf","Rx paths mirror the design"],["Authentic and secured PDU IDs","Check PDU lengths","Validate routing references"],"In the P D U Router, connect the authentic communication message to Sec O C and the secured message to C A N Interface. Configure the corresponding receive routing and verify the P D U identifiers and lengths."),
("CanIf and CAN FD",["Tx / Rx PDU mapping","Configured CAN identifier","CAN FD payload and padding"],["Match both ECUs","Check bus load and deadlines","Verify actual bench frames"],"Configure the corresponding C A N Interface transmit and receive P D U references and network identifier. Check the C A N F D payload length and padding policy. Measure bus load and verify the actual transmitted frames."),
("DCM secure diagnostics",["UDS 0x27: SecurityAccess","UDS 0x29: Authentication","Session and access restrictions"],["Restrict protected operations","Authorized service policies","Test rejection and recovery"],"The Diagnostic Communication Manager controls diagnostic services. Service hexadecimal twenty seven is Security Access, and hexadecimal twenty nine is Authentication. Configure the permitted sessions and operations according to the approved diagnostic security policy."),
("SecurityAccess configuration",["Configured security levels","Authorized service references","Attempt limits and delay"],["Approved authentication design","Protected secret handling","No training keys in vehicles"],"For Security Access, configure the permitted security levels, service references, attempt limits and delay behavior. Use an approved security algorithm and protected key management. Never deploy training secrets in a vehicle."),
("Authentication and certificates",["Trust anchors and chain validation","Proof of possession","Authorized diagnostic roles"],["Validate certificate policy","Enforce operation permissions","Check failure handling"],"Certificate based diagnostic authentication requires configured trust anchors, certificate validation, proof of possession and role permissions. The selected diagnostic authentication method and vendor implementation determine the exact configuration."),
("Key Manager — KeyM",["Key and certificate references","Certificate validation policy","Update / validity handling"],["Controlled provisioning","Lifecycle and revocation policy","Protected storage"],"The Key Manager supports configured key and certificate lifecycle functions. Define key and certificate references, validation policies, validity handling and the authorized update process. Integrate the approved storage and provisioning implementation."),
("Secure Boot",["Trusted root","Authenticated firmware","Verified boot chain"],["Verify before execution","Reject unauthorized software","Approved recovery path"],"Secure boot establishes trust in software before execution. Configure the platform's verified boot chain, trusted root and authenticated firmware. Test the approved recovery behavior rather than bypassing verification."),
("Secure Flash",["Authenticate update package","Rollback policy","Recovery and atomicity design"],["Power interruption tests","Reject unauthorized update","Verify installed software"],"Secure flashing must authenticate the update and enforce rollback protection according to policy. Test interrupted updates and recovery. A successful download response alone is not proof that the installed software is trustworthy."),
("IdsM event configuration",["Security event IDs","Severity / filtering policy","Buffering and reporting"],["Authentication failures","Diagnostic access violations","Report evidence, not raw secrets"],"Configure the Intrusion Detection System Manager with relevant security events, filtering, buffering and reporting policy. Repeated authentication failures can be one configured event source. Avoid exposing protected information in diagnostic reports."),
("Infineon AURIX HSM",["Protected execution environment","Approved crypto firmware","Host-to-HSM service interface"],["Key slot mapping: vendor-specific","Check initialization and access","Measure cryptographic latency"],"On the AURIX target, the hardware security module provides a protected environment for security functions. Actual key slots, firmware interfaces and restrictions depend on the vendor implementation. Verify initialization and service availability."),
("Generation and integration",["Validate module references","Generate BSW configuration","Build with approved crypto driver"],["Check configuration consistency","Integrate application and network","Run authorized bench tests"],"Validate the complete configuration and resolve references before generating the basic software configuration files. Build and integrate with the application and approved crypto driver. Record the exact configuration and software versions."),
("Positive bench test",["Known valid protected PDU","Correct freshness progression","Expected receiver acceptance"],["Check trusted signal value","Measure latency","Record traceable evidence"],"On an authorized bench, first verify that a valid protected frame is accepted and that the trusted signal is delivered. Measure authentication latency and record the requirements, expected behavior and test evidence."),
("Negative bench tests",["Invalid authenticator","Repeated or stale freshness","Missing key / resource overload"],["Expected rejection policy","Reset synchronization","Verify security event handling"],"Validate negative conditions on an authorized test bench, including incorrect authentication, repeated messages, stale freshness, reset synchronization, missing keys and resource overload. Confirm the configured rejection and reporting behavior."),
("Timing and traceability",["Authentication execution time","Bus load and queue utilization","Diagnostic authorization checks"],["Worst-case timing budget","Security requirements → test cases","Document pass and fail criteria"],"Measure authentication latency, bus load and queue utilization. Verify diagnostic authorization decisions and security event reporting. Connect each security requirement to measurable pass criteria and preserve the evidence."),
("Configuration recap",["Crypto Driver → CryIf → CSM","SecOC → PduR → CanIf","DCM / KeyM / IdsM"],["Consistent Tx and Rx settings","Protected key lifecycle","Requirement-based validation"],"Remember the configuration chain: Crypto Driver, Crypto Interface, Crypto Service Manager, Sec O C, P D U Router and C A N Interface. Transmit and receive configurations must agree. Validate key lifecycle, diagnostics and communication together."),
("Independent training",["AUTOSAR Classic R24-11","Original schematic illustrations","No copied vendor configuration screens"],["Example values are illustrative","Use actual ECU requirements","Verify vendor-specific parameters"],"This is independent training content based on AUTOSAR Classic release R twenty four eleven. Example values and schematic screens must be adapted to your actual security requirements and vendor tool.")
]
def text(d, xy, s, size, color=WHITE, bold=False): d.text(xy,s,font=f(size,bold),fill=color)
def wrap(d,s,font,width):
    out=[]; line=""
    for word in s.split():
        test=(line+" "+word).strip()
        if d.textlength(test,font=font)>width and line: out.append(line); line=word
        else: line=test
    if line:out.append(line)
    return out
def panel(d,x,y,w,h,title,rows,color):
    d.rounded_rectangle((x,y,x+w,y+h),radius=26,fill=PANEL,outline="#29465e",width=2)
    text(d,(x+32,y+24),title,31,color,True)
    yy=y+100
    for j,row in enumerate(rows):
        d.rounded_rectangle((x+28,yy-10,x+w-28,yy+98),radius=16,fill="#102237")
        d.ellipse((x+48,yy+15,x+60,yy+27),fill=color)
        lines=wrap(d,row,f(30),w-130)
        for k,line in enumerate(lines):text(d,(x+82,yy+k*37),line,30)
        yy+=125
def card(i,scene):
    title,a,b,n=scene; im=Image.new("RGB",(W,H),BG);d=ImageDraw.Draw(im)
    text(d,(84,48),"KNOWLEDGE UNIVERSE  /  AUTOMOTIVE CYBERSECURITY",25,GREEN,True)
    text(d,(84,110),title,60,WHITE,True)
    text(d,(84,190),"AUTOSAR CLASSIC R24-11   •   SCHEMATIC CONFIGURATION",25,MUTED)
    if i==14:
        text(d,(84,300),"SECURED I-PDU: 10 BYTES  •  CAN FD FRAME: 12 BYTES",33,WHITE,True)
        xx=84
        for label,nbytes,col in [("AUTHENTIC PDU",4,BLUE),("FRESHNESS",2,PURPLE),("MAC",4,GREEN),("PAD",2,MUTED)]:
            ww=int(1752*nbytes/12)
            d.rounded_rectangle((xx,390,xx+ww-8,600),radius=20,fill=col)
            text(d,(xx+24,429),label,27,BG,True);text(d,(xx+24,490),str(nbytes)+" bytes",43,BG,True);xx+=ww
        text(d,(84,660),"Padding belongs to the network mapping; it is not automatically part of the SecOC authenticator.",29,AMBER)
    else:
        panel(d,84,270,825,530,"CONFIGURATION / CONCEPT",a,BLUE)
        panel(d,1011,270,825,530,"ENGINEERING CHECK",b,GREEN)
        d.line((928,520,991,520),fill=PURPLE,width=9);d.polygon([(991,520),(966,505),(966,535)],fill=PURPLE)
    d.rounded_rectangle((84,849,1836,965),radius=18,fill="#08121f")
    cap=" ".join(n.split())
    lines=wrap(d,cap,f(24),1680)
    for j,line in enumerate(lines[:3]):text(d,(110,862+j*30),line,24,MUTED)
    text(d,(84,1000),f"SCENE {i+1:02d} / {len(SCENES):02d}   •   TRAINING VALUES, NOT PRODUCTION SETTINGS",23,MUTED)
    d.rounded_rectangle((84,1040,1836,1051),radius=5,fill="#34506a")
    d.rounded_rectangle((84,1040,84+int(1752*(i+1)/len(SCENES)),1051),radius=5,fill=GREEN)
    path=OUT/f"scene-{i+1:02d}.png";im.save(path);return path
def stamp(s):
    ms=round(s*1000);return f"{ms//3600000:02d}:{ms//60000%60:02d}:{ms//1000%60:02d},{ms%1000:03d}"
def run(cmd):subprocess.run(cmd,check=True)
tts=Kokoro("kokoro-v1.0.onnx","voices-v1.0.bin")
audio=[]; frames=[]; timeline=[]; srt=[]; cursor=0; rate0=None
for i,scene in enumerate(SCENES):
    print(f"Scene {i+1}/{len(SCENES)}: {scene[0]}",flush=True)
    path=card(i,scene)
    samples,rate=tts.create(scene[3],voice="af_heart",speed=0.96,lang="en-us")
    x=np.asarray(samples,dtype=np.float32).reshape(-1)
    if rate0 is None:rate0=rate
    if rate!=rate0 or not np.isfinite(x).all() or len(x)==0:raise ValueError("Invalid voice clip")
    count=math.ceil((len(x)+int(rate*.25))*30/rate); target=round((sum(frames)+count)*rate/30)-cursor
    audio.append(np.pad(x,(0,max(0,target-len(x)))))
    start=cursor/rate; end=(cursor+len(x))/rate; cursor+=len(audio[-1]);frames.append(count)
    timeline.append({"scene":i+1,"title":scene[0],"start":start,"spoken_end":end,"end":cursor/rate,"frames":count})
    srt.append(f"{i+1}\n{stamp(start)} --> {stamp(end)}\n"+"\n".join(textwrap.wrap(scene[3],80))+"\n")
wave=np.concatenate(audio);meter=pyln.Meter(rate0);loud=meter.integrated_loudness(wave);wave=pyln.normalize.loudness(wave,loud,-16);peak=np.max(np.abs(wave))
if peak>.95:wave*=.95/peak
sf.write(OUT/"narration.wav",wave,rate0,subtype="PCM_16")
(OUT/"subtitles.srt").write_text("\n".join(srt),encoding="utf8")
(OUT/"timeline.json").write_text(json.dumps(timeline,indent=2),encoding="utf8")
(OUT/"chapters.txt").write_text("\n".join(f"{int(t['start'])//60:02d}:{int(t['start'])%60:02d} {t['title']}" for t in timeline),encoding="utf8")
(OUT/"sources.txt").write_text("AUTOSAR R24-11: https://www.autosar.org/standards/classic-platform\nSecOC protocol: https://www.autosar.org/fileadmin/standards/R24-11/FO/AUTOSAR_FO_PRS_SecOcProtocol.pdf\nKokoro ONNX: https://github.com/thewh1teagle/kokoro-onnx\nExample values are illustrative; vendor-specific configuration must be verified.\n")
# Render each still as a scene with a moving position marker. Audio duration governs frame count.
for i,count in enumerate(frames):
    print(f"Encoding scene {i+1}/{len(frames)}",flush=True)
    vf=f"drawtext=fontfile={BOLD}:text=●:fontsize=26:fontcolor=0x34d399:x='84+1720*t/{count/30}':y=1018,format=yuv420p"
    run(["ffmpeg","-hide_banner","-loglevel","error","-y","-loop","1","-framerate","30","-i",str(OUT/f"scene-{i+1:02d}.png"),"-frames:v",str(count),"-vf",vf,"-an","-c:v","libx264","-preset","ultrafast","-crf","18","-threads","2",str(OUT/f"segment-{i+1:02d}.mp4")])
(OUT/"concat.txt").write_text("\n".join(f"file 'segment-{i+1:02d}.mp4'" for i in range(len(frames)))+"\n")
run(["ffmpeg","-hide_banner","-loglevel","error","-y","-f","concat","-safe","0","-i",str(OUT/"concat.txt"),"-i",str(OUT/"narration.wav"),"-c:v","copy","-c:a","aac","-b:a","160k","-movflags","+faststart","-shortest",str(OUT/"Automotive-Cybersecurity-Masterclass.mp4")])
run(["ffprobe","-v","error","-show_entries","stream=codec_name,width,height,r_frame_rate:format=duration,size","-of","json",str(OUT/"Automotive-Cybersecurity-Masterclass.mp4")])
for p in OUT.glob("segment-*.mp4"):p.unlink()
