using System.Text.Json;
using _12.Core.Adapters;
namespace _12.Core.Build;
public sealed record BuildHistoryEntry(string Id, DateTimeOffset CompletedAt, string Target, string Profile, BuildResult Result, BuildArtifact[] Artifacts);
public sealed class BuildHistoryService
{
 public const int MaximumEntries=50;
 private static readonly JsonSerializerOptions Options=new(){WriteIndented=true};
 public async Task<IReadOnlyList<BuildHistoryEntry>> LoadAsync(string projectRoot,CancellationToken cancellationToken=default)
 {
  var path=GetPath(projectRoot,false);if(!File.Exists(path))return [];NoLink(new FileInfo(path));
  try{await using var stream=new FileStream(path,FileMode.Open,FileAccess.Read,FileShare.Read,4096,FileOptions.Asynchronous);var items=await JsonSerializer.DeserializeAsync<List<BuildHistoryEntry>>(stream,Options,cancellationToken)??throw new InvalidDataException("Build history is empty.");return items.Where(x=>x is not null&&!string.IsNullOrWhiteSpace(x.Id)).OrderByDescending(x=>x.CompletedAt).Take(MaximumEntries).Select(x=>Sanitize(projectRoot,x)).ToArray();}
  catch(JsonException ex){throw new InvalidDataException($"Build history is malformed and was not overwritten: {path}",ex);}
 }
 public async Task<IReadOnlyList<BuildHistoryEntry>> AppendAsync(string projectRoot,BuildHistoryEntry entry,CancellationToken cancellationToken=default)
 {
  var items=await LoadAsync(projectRoot,cancellationToken);var updated=items.Where(x=>x.Id!=entry.Id).Append(Sanitize(projectRoot,entry)).OrderByDescending(x=>x.CompletedAt).Take(MaximumEntries).ToArray();var path=GetPath(projectRoot,true);var temp=Path.Combine(Path.GetDirectoryName(path)!,$".build-history.{Guid.NewGuid():N}.tmp");
  try{await using(var stream=new FileStream(temp,FileMode.CreateNew,FileAccess.Write,FileShare.None,4096,FileOptions.Asynchronous|FileOptions.WriteThrough)){await JsonSerializer.SerializeAsync(stream,updated,Options,cancellationToken);await stream.FlushAsync(cancellationToken);}File.Move(temp,path,true);}finally{if(File.Exists(temp))File.Delete(temp);}return updated;
 }
 private static BuildHistoryEntry Sanitize(string rootPath,BuildHistoryEntry entry){var root=Path.GetFullPath(rootPath);var artifacts=(entry.Artifacts??[]).Where(a=>SafePath(root,a.FullPath)).Select(a=>Refresh(a.FullPath)).Where(a=>a is not null).Cast<BuildArtifact>().ToArray();return entry with{Artifacts=artifacts};}
 private static bool SafePath(string root,string path){try{var full=Path.GetFullPath(path,root);var rel=Path.GetRelativePath(root,full);if(rel==".."||rel.StartsWith(".."+Path.DirectorySeparatorChar,OperatingSystem.IsWindows()?StringComparison.OrdinalIgnoreCase:StringComparison.Ordinal)||Path.IsPathRooted(rel))return false;var current=root;foreach(var part in rel.Split(Path.DirectorySeparatorChar,Path.AltDirectorySeparatorChar)){if(part.Length==0||part==".")continue;current=Path.Combine(current,part);FileSystemInfo info=Directory.Exists(current)?new DirectoryInfo(current):new FileInfo(current);if(!info.Exists)return false;NoLink(info);}return File.Exists(full)||Directory.Exists(full);}catch(Exception ex)when(ex is IOException or UnauthorizedAccessException or ArgumentException or NotSupportedException){return false;}}
 private static BuildArtifact? Refresh(string path){try{if(Directory.Exists(path)){var d=new DirectoryInfo(path);return new BuildArtifact(d.FullName,d.Name,BuildArtifactService.Classify(path,true),true,0,d.LastWriteTimeUtc);}var f=new FileInfo(path);return new BuildArtifact(f.FullName,f.Name,BuildArtifactService.Classify(path),false,f.Length,f.LastWriteTimeUtc);}catch(IOException){return null;}catch(UnauthorizedAccessException){return null;}}
 private static string GetPath(string rootPath,bool create){var root=Path.GetFullPath(rootPath);if(!Directory.Exists(root))throw new DirectoryNotFoundException(root);var dir=Path.Combine(root,".12");if(Directory.Exists(dir))NoLink(new DirectoryInfo(dir));else if(create)Directory.CreateDirectory(dir);var path=Path.Combine(dir,"build-history.json");if(File.Exists(path))NoLink(new FileInfo(path));return path;}
 private static void NoLink(FileSystemInfo info){if(info.LinkTarget is not null||info.Attributes.HasFlag(FileAttributes.ReparsePoint))throw new UnauthorizedAccessException($"Build history refuses symbolic links: {info.FullName}");}
}